package com.example.elixir

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class OverlayService : Service() {

    private val engine = ElixirEngine()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private var root: LinearLayout? = null
    private lateinit var title: TextView
    private lateinit var sub: TextView
    private lateinit var bar: BarView
    private lateinit var controls: LinearLayout

    private val ticker = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 100)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        buildOverlay()
        handler.post(ticker)
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        root?.let { wm.removeView(it) }
        root = null
        super.onDestroy()
    }

    // ---------- 포그라운드 알림 ----------
    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CH_ID, "엘릭서 카운터", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val n = Notification.Builder(this, CH_ID)
            .setContentTitle("엘릭서 카운터 실행 중")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    // ---------- 오버레이 UI ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun roundBg(color: Int, radiusDp: Int = 8) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    private fun makeBtn(label: String, w: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label
        setTextColor(Color.WHITE)
        textSize = 14f
        gravity = Gravity.CENTER
        background = roundBg(0xCC3A3A4F.toInt())
        layoutParams = LinearLayout.LayoutParams(dp(w), dp(38)).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) }
        setOnClickListener { onClick() }
    }

    private fun buildOverlay() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundBg(0xD914141C.toInt(), 12)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }

        // 헤더: 드래그로 이동, 탭하면 접기/펴기
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        title = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 13f; text = "대기 (시작 버튼)"
        }
        bar = BarView(this).apply { layoutParams = LinearLayout.LayoutParams(dp(150), dp(14)) }
        sub = TextView(this).apply { setTextColor(0xFFAAAABB.toInt()); textSize = 10f }
        header.addView(title); header.addView(bar); header.addView(sub)
        panel.addView(header)

        // 컨트롤: 1~9 그리드 + 보정 버튼
        controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (row in 0 until 3) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (col in 1..3) {
                val cost = row * 3 + col
                r.addView(makeBtn("$cost", 46) { engine.spend(cost) })
            }
            controls.addView(r)
        }
        val adj = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        adj.addView(makeBtn("-1", 46) { engine.adjust(-1.0) })
        adj.addView(makeBtn("+1", 46) { engine.adjust(+1.0) })
        adj.addView(makeBtn("10", 46) { engine.setValue(10.0) })
        controls.addView(adj)
        val act = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        act.addView(makeBtn("시작", 70) { engine.reset() })
        act.addView(makeBtn("0", 70) { engine.setValue(0.0) })
        controls.addView(act)
        panel.addView(controls)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8); y = dp(120)
            alpha = 0.9f
        }

        header.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0f; var sy = 0f; var ox = 0; var oy = 0; var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = e.rawX; sy = e.rawY; ox = params.x; oy = params.y; moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - sx; val dy = e.rawY - sy
                        if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                        if (moved) {
                            params.x = ox + dx.toInt(); params.y = oy + dy.toInt()
                            wm.updateViewLayout(panel, params)
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) {
                        controls.visibility =
                            if (controls.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                        wm.updateViewLayout(panel, params)
                    }
                }
                return true
            }
        })

        root = panel
        wm.addView(panel, params)
    }

    private fun refresh() {
        val s = engine.snapshot()
        val (label, color) = when {
            s.value >= 7 -> "여유 있음" to 0xFF4CD964.toInt()
            s.value >= 3.5 -> "빠듯함" to 0xFFFFCC00.toInt()
            else -> "거의 없음" to 0xFFFF4D4D.toInt()
        }
        if (!s.running) {
            title.text = "대기 (시작 버튼)"
            title.setTextColor(Color.WHITE)
            sub.text = ""
            bar.set(0.5f, 0xFF666680.toInt())
            return
        }
        val m = s.gameSec.toInt() / 60
        val sec = s.gameSec.toInt() % 60
        title.text = String.format("%.1f · %s", s.value, label)
        title.setTextColor(color)
        sub.text = String.format("%d:%02d · %s · 낭비 %.1f", m, sec, s.phase, s.leak)
        bar.set((s.value / ElixirEngine.MAX).toFloat(), color)
    }

    private class BarView(ctx: Context) : View(ctx) {
        private var frac = 0f
        private var color = Color.GREEN
        private val bg = Paint().apply { this.color = 0xFF2A2A38.toInt() }
        private val fg = Paint()
        private val tick = Paint().apply { this.color = 0xFF14141C.toInt(); strokeWidth = 2f }

        fun set(f: Float, c: Int) { frac = f; color = c; invalidate() }

        override fun onDraw(c: Canvas) {
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)
            fg.color = color
            c.drawRect(0f, 0f, width * frac, height.toFloat(), fg)
            for (i in 1..9) c.drawLine(width * i / 10f, 0f, width * i / 10f, height.toFloat(), tick)
        }
    }

    companion object {
        private const val CH_ID = "elixir_counter"
    }
}
