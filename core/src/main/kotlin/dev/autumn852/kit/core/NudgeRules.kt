package dev.autumn852.kit.core

import java.time.Instant
import java.time.ZoneId

/**
 * Decides whether the fox should send a gentle nudge right now, and about which need. Deliberately
 * shy: only in the daytime, at most three a day, at least three hours apart, never about something she
 * just did, and it goes quiet if she hasn't logged anything for three days (no chasing).
 */
object NudgeRules {
    const val START_HOUR = 9
    const val END_HOUR = 21
    const val MAX_PER_DAY = 3
    const val MIN_GAP_MS = 3L * 60 * 60 * 1000
    const val RECENT_CARE_MS = 2L * 60 * 60 * 1000
    const val AWAY_PAUSE_MS = 72L * 60 * 60 * 1000
    const val THRESHOLD = 35.0

    fun pick(
        events: List<CareEvent>,
        goals: Goals,
        nowMillis: Long,
        zone: ZoneId,
        sentToday: Int,
        lastNudgeMillis: Long?,
    ): Need? {
        val hour = Instant.ofEpochMilli(nowMillis).atZone(zone).hour
        if (hour < START_HOUR || hour >= END_HOUR) return null
        if (sentToday >= MAX_PER_DAY) return null
        if (lastNudgeMillis != null && nowMillis - lastNudgeMillis < MIN_GAP_MS) return null
        val lastEvent = events.maxOfOrNull { it.timeMillis }
        if (lastEvent != null && nowMillis - lastEvent > AWAY_PAUSE_MS) return null

        val needs = FoxEngine.needsAt(events, goals, nowMillis, zone)
        return needs.entries
            .filter { it.value < THRESHOLD }
            .filter { (need, _) -> events.none { it.kind.need == need && nowMillis - it.timeMillis < RECENT_CARE_MS } }
            .minByOrNull { it.value }
            ?.key
    }
}
