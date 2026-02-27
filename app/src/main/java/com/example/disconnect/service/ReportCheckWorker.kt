package com.example.disconnect.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.disconnect.data.PreferencesManager
import com.example.disconnect.data.WellnessRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class ReportCheckWorker(
    private val ctx: Context,
    params: WorkerParameters
) : CoroutineWorker(ctx, params) {

    companion object {
        // Notification channels
        private const val CHANNEL_ALERTS  = "parent_alerts"   // DEFAULT importance — general alerts
        private const val CHANNEL_CONTENT = "content_alerts"  // HIGH importance — harmful content banner

        // Notification IDs
        private const val NOTIF_ALERTS     = 2001
        private const val NOTIF_SCREEN     = 2002
        private const val NOTIF_MONITORING = 2003
        private const val NOTIF_CONTENT    = 2004  // harmful content detected right now

        // Cooldown keys (SharedPreferences)
        private const val PREFS_NAME               = "report_worker_prefs"
        private const val KEY_LAST_CONTENT_NOTIF   = "last_content_notif_ts"
        private const val KEY_LAST_WELLNESS_NOTIF  = "last_wellness_notif_ts"

        // Cooldown / window durations (kept short for demo purposes)
        private const val CONTENT_COOLDOWN_MS  =  2 * 60 * 1000L  // 2 min between content alerts
        private const val WELLNESS_COOLDOWN_MS =  2 * 60 * 1000L  // 2 min between wellness tips
        private const val RECENT_WINDOW_MS     =  5 * 60 * 1000L  // content entry must be < 5 min old
    }

    override suspend fun doWork(): Result {
        val prefs = PreferencesManager(ctx)
        val mode  = prefs.appModeFlow.first()
        if (mode != "parent") return Result.success()

        // Schedule next BEFORE any network calls so a transient error never breaks the chain.
        scheduleNext()

        val serverIp = prefs.serverIpFlow.first()
        val childId  = prefs.childIdFlow.first()
        val repo     = WellnessRepository(serverIp)

        val report = repo.getReport(childId).getOrNull() ?: return Result.success()

        ensureChannels()

        val sp  = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()

        // ── Permission / monitoring alerts ───────────────────────────────────
        if (report.alerts.any { it.permission == "monitoring_stopped" }) {
            showNotification(
                channel = CHANNEL_ALERTS,
                id      = NOTIF_MONITORING,
                title   = "DisConnect Alert",
                text    = "Child's monitoring service was turned off"
            )
        }
        if (report.alerts.any { it.permission != "monitoring_stopped" }) {
            showNotification(
                channel = CHANNEL_ALERTS,
                id      = NOTIF_ALERTS,
                title   = "DisConnect Alert",
                text    = "⚠️ Child disabled a protection"
            )
        }

        // ── Harmful content detected right now ───────────────────────────────
        val lastContentNotif = sp.getLong(KEY_LAST_CONTENT_NOTIF, 0L)
        if (now - lastContentNotif >= CONTENT_COOLDOWN_MS) {
            val contentLog = repo.getContentLog(childId).getOrNull()
            val recentEntry = contentLog?.entries
                ?.filter { (it.ts * 1000).toLong() >= now - RECENT_WINDOW_MS }
                ?.filter { it.contentLabel in listOf("brainrot", "toxic") }
                ?.maxByOrNull { it.ts }

            if (recentEntry != null) {
                val appDisplay = recentEntry.appName
                    .replaceFirstChar { it.uppercase() }
                    .replace("musically", "TikTok")
                val isToxic = recentEntry.contentLabel == "toxic"
                val title = if (isToxic)
                    "⚠️ Harmful content — $appDisplay"
                else
                    "Your child is watching harmful content"
                val body = buildString {
                    append("В приложении $appDisplay")
                    recentEntry.snippet.takeIf { it.isNotBlank() }?.let { append(" — $it") }
                }
                showBigTextNotification(
                    id      = NOTIF_CONTENT,
                    title   = title,
                    summary = "В приложении $appDisplay",
                    bigText = body
                )
                sp.edit().putLong(KEY_LAST_CONTENT_NOTIF, now).apply()
            }
        }

        // ── Cumulative brainrot alert (cooldown: 15 min) ─────────────────────
        val lastWellnessNotif = sp.getLong(KEY_LAST_WELLNESS_NOTIF, 0L)
        if (report.totalBrainrotSec >= 60 && now - lastWellnessNotif >= WELLNESS_COOLDOWN_MS) {
            val minutes = report.totalBrainrotSec / 60
            showNotification(
                channel = CHANNEL_ALERTS,
                id      = NOTIF_SCREEN,
                title   = "Your child has been watching harmful content for $minutes min",
                text    = "Open the app to see details and suggestions"
            )
            sp.edit().putLong(KEY_LAST_WELLNESS_NOTIF, now).apply()
        }

        return Result.success()
    }

    private fun scheduleNext() {
        val next = OneTimeWorkRequestBuilder<ReportCheckWorker>()
            .setInitialDelay(1, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            "parent_report_check",
            ExistingWorkPolicy.REPLACE,
            next
        )
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALERTS,
                    "Parent Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Permission and wellness alerts for parents" }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_CONTENT,
                    "Harmful Content Detected",
                    NotificationManager.IMPORTANCE_HIGH  // heads-up banner
                ).apply { description = "Shown when child opens harmful content right now" }
            )
        }
    }

    /** PendingIntent that opens the app (parent dashboard) when the notification is tapped. */
    private fun launchIntent(): PendingIntent {
        val open = ctx.packageManager
            .getLaunchIntentForPackage(ctx.packageName)
            ?.apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
            ?: Intent()
        return PendingIntent.getActivity(
            ctx, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun showNotification(channel: String, id: Int, title: String, text: String) {
        val notif = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(launchIntent())
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, notif)
    }

    /** Shows a banner-style (high priority) notification with expandable text. */
    private fun showBigTextNotification(id: Int, title: String, summary: String, bigText: String) {
        val notif = NotificationCompat.Builder(ctx, CHANNEL_CONTENT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(launchIntent())
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, notif)
    }
}
