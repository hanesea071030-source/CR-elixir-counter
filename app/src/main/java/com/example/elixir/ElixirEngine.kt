package com.example.elixir

import android.os.SystemClock

/** PC 버전과 같은 엘릭서 계산 로직. 모든 메서드는 동기화되어 있어요. */
class ElixirEngine {

    data class Snapshot(
        val value: Double,
        val leak: Double,
        val gameSec: Double,
        val phase: String,
        val running: Boolean
    )

    private class Phase(val startSec: Double, val secPerElixir: Double, val name: String)

    // 일반 0~120초, 2배 120~240초(일반 경기 후반 + 연장 전반), 3배 240초~
    private val phases = listOf(
        Phase(0.0, 2.8, "일반"),
        Phase(120.0, 1.4, "2배"),
        Phase(240.0, 0.93, "3배")
    )

    private var value = START
    private var startAt = 0.0
    private var last = 0.0
    private var leak = 0.0
    private var running = false

    private fun nowSec() = SystemClock.elapsedRealtime() / 1000.0

    private fun phaseAt(t: Double): Phase = phases.last { t >= it.startSec }

    private fun tick() {
        val now = nowSec()
        var t = last - startAt
        val end = now - startAt
        while (t < end) {
            val p = phaseAt(t)
            val next = phases.map { it.startSec }.filter { it > t }.minOrNull() ?: Double.MAX_VALUE
            val stepEnd = minOf(end, next)
            val gain = (stepEnd - t) / p.secPerElixir
            val room = MAX - value
            if (gain > room) {
                leak += gain - room
                value = MAX
            } else {
                value += gain
            }
            t = stepEnd
        }
        last = now
    }

    @Synchronized
    fun reset() {
        value = START
        leak = 0.0
        startAt = nowSec()
        last = startAt
        running = true
    }

    @Synchronized
    fun spend(cost: Int) {
        if (!running) return
        tick()
        value = maxOf(0.0, value - cost)
    }

    @Synchronized
    fun adjust(delta: Double) {
        if (!running) return
        tick()
        value = (value + delta).coerceIn(0.0, MAX)
    }

    @Synchronized
    fun setValue(v: Double) {
        if (!running) return
        tick()
        value = v.coerceIn(0.0, MAX)
    }

    @Synchronized
    fun snapshot(): Snapshot {
        if (!running) return Snapshot(START, 0.0, 0.0, "대기", false)
        tick()
        val gt = last - startAt
        return Snapshot(value, leak, gt, phaseAt(gt).name, true)
    }

    companion object {
        const val MAX = 10.0
        const val START = 5.0
    }
}
