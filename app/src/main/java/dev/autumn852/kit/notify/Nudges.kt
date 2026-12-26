package dev.autumn852.kit.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.autumn852.kit.KitApp
import dev.autumn852.kit.MainActivity
import dev.autumn852.kit.R
import dev.autumn852.kit.core.MoodLines
import dev.autumn852.kit.core.Need
import dev.autumn852.kit.core.NudgeRules
import dev.autumn852.kit.data.toEvent
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Gentle nudges from the fox. A background check runs about every two hours on the phone itself (no
 * network, no Claude) and posts at most one notification, following [NudgeRules].
 */
object Nudges {
    private const val CHANNEL = "fox_nudges"
    private const val WORK = "fox-nudges"
    private const val NOTIFICATION_ID = 1

    fun setUp(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Nudges from your fox", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "A gentle nudge when your fox is hungry, thirsty, sleepy or restless. At most three a day."
        }
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)

        val request = PeriodicWorkRequestBuilder<NudgeWorker>(2, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Android 13 and newer need a runtime permission before any notification shows. */
    fun needsPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun canPost(context: Context): Boolean =
        !needsPermission(context) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    @SuppressLint("MissingPermission")
    fun post(context: Context, foxName: String, need: Need, seed: Int) {
        if (!canPost(context)) return
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = MoodLines.nudge(need, foxName, seed)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_fox)
            .setContentTitle(foxName)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }
}

/** Remembers how many nudges went out today and when the last one was. */
private class NudgeLog(context: Context) {
    private val prefs = context.getSharedPreferences("nudges", Context.MODE_PRIVATE)

    fun sentToday(now: Long, zone: ZoneId): Int =
        if (prefs.getLong("day", -1) == day(now, zone)) prefs.getInt("count", 0) else 0

    fun last(): Long? = prefs.getLong("last", 0L).takeIf { it > 0 }

    fun record(now: Long, zone: ZoneId) {
        val count = sentToday(now, zone) + 1
        prefs.edit().putLong("day", day(now, zone)).putInt("count", count).putLong("last", now).apply()
    }

    private fun day(now: Long, zone: ZoneId) = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toEpochDay()
}

class NudgeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as KitApp
        val settings = app.settingsStore.settings.first()
        if (!settings.onboarded || !settings.nudges || !Nudges.canPost(app)) return Result.success()

        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val events = app.database.care().sinceOnce(now - 80L * 60 * 60 * 1000).map { it.toEvent() }
        val log = NudgeLog(app)
        val need = NudgeRules.pick(events, settings.goals, now, zone, log.sentToday(now, zone), log.last())
            ?: return Result.success()
        Nudges.post(app, settings.foxName, need, (now / 3_600_000L).toInt())
        log.record(now, zone)
        return Result.success()
    }
}
