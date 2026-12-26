package dev.autumn852.kit.core

import kotlin.math.pow

data class WeightEntry(val timeMillis: Long, val kg: Double)

data class TrendPoint(val timeMillis: Long, val weightKg: Double, val trendKg: Double)

/**
 * Daily weight jumps around with water and food. The trend is an exponentially smoothed average
 * (about 10 percent per day toward each new weigh-in, scaled by the days in between), which shows the
 * real direction without the noise.
 */
object WeightTrend {
    private const val DAILY_KEEP = 0.9
    private const val DAY_MS = 86_400_000.0

    fun trend(entries: List<WeightEntry>): List<TrendPoint> {
        val sorted = entries.sortedBy { it.timeMillis }
        if (sorted.isEmpty()) return emptyList()
        val out = ArrayList<TrendPoint>(sorted.size)
        var t = sorted.first().kg
        var lastTime = sorted.first().timeMillis
        for (e in sorted) {
            val days = ((e.timeMillis - lastTime) / DAY_MS).coerceAtLeast(0.0)
            val alpha = if (out.isEmpty()) 1.0 else (1 - DAILY_KEEP.pow(days.coerceAtLeast(0.25)))
            t += alpha * (e.kg - t)
            lastTime = e.timeMillis
            out += TrendPoint(e.timeMillis, e.kg, t)
        }
        return out
    }

    /** Change in the trend over the last 7 days, or null without enough history. */
    fun weeklyChangeKg(points: List<TrendPoint>): Double? {
        val last = points.lastOrNull() ?: return null
        val weekAgo = last.timeMillis - 7 * DAY_MS.toLong()
        val before = points.lastOrNull { it.timeMillis <= weekAgo } ?: return null
        return last.trendKg - before.trendKg
    }
}
