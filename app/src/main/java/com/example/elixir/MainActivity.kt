package com.example.elixir

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        status = TextView(this).apply { textSize = 16f; gravity = Gravity.CENTER }
        val permBtn = Button(this).apply {
            text = "1. 오버레이 권한 설정"
            setOnClickListener {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            }
        }
        val startBtn = Button(this).apply {
            text = "2. 오버레이 시작"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    startForegroundService(Intent(this@MainActivity, OverlayService::class.java))
                } else {
                    status.text = "먼저 오버레이 권한을 허용해 주세요."
                }
            }
        }
        val stopBtn = Button(this).apply {
            text = "오버레이 종료"
            setOnClickListener { stopService(Intent(this@MainActivity, OverlayService::class.java)) }
        }
        layout.addView(status); layout.addView(permBtn); layout.addView(startBtn); layout.addView(stopBtn)
        setContentView(layout)

        // 안드로이드 13+: 포그라운드 알림이 보이려면 알림 권한이 필요해요 (없어도 동작은 함)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
    }

    override fun onResume() {
        super.onResume()
        status.text = if (Settings.canDrawOverlays(this)) "오버레이 권한: 허용됨" else "오버레이 권한: 필요함"
    }
}
