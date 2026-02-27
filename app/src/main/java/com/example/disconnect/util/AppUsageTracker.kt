package com.example.disconnect.util

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build

/**
 * Wraps [UsageStatsManager] to detect which app is currently in the foreground
 * and to calculate per-app usage totals.
 *
 * Requires [android.Manifest.permission.PACKAGE_USAGE_STATS] — a "special"
 * permission the user must grant via Settings → Apps → Special Access → Usage Access.
 */
class AppUsageTracker(private val context: Context) {

    private val usageStats =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    // ── Social-media package heuristics ───────────────────────────────────────

    private val socialMediaPackages = setOf(
        "com.zhiliaoapp.musically",   // TikTok (global)
        "com.ss.android.ugc.trill",   // TikTok (some markets)
        "com.instagram.android",
        "com.snapchat.android",
        "com.twitter.android",
        "com.x.android",
        "com.facebook.katana",
        "com.facebook.orca",
        "com.google.android.youtube",
        "com.reddit.frontpage",
        "com.tumblr",
        "com.pinterest",
    )

    // Partial-name check: anything containing these strings is also social media
    private val socialMediaKeywords = listOf("tiktok", "reels", "shorts", "instagram", "snapchat")

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Returns the package name of the app currently in the foreground by
     * scanning up to 2 hours of events and finding the package whose most
     * recent recorded event is MOVE_TO_FOREGROUND.
     *
     * This correctly handles apps that were opened once and have been in the
     * foreground for an extended period with no new events in the last few seconds.
     */
    fun currentForegroundApp(): String? {
        val end   = System.currentTimeMillis()
        val start = end - 2 * 60 * 60_000L   // look back up to 2 hours

        // For each package, track the most recent foreground/background event
        val lastEvent = mutableMapOf<String, Pair<Int, Long>>() // pkg → (eventType, ts)
        val events = usageStats.queryEvents(start, end)
        val event  = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val type = event.eventType
            if (type == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                type == UsageEvents.Event.MOVE_TO_BACKGROUND) {
                val existing = lastEvent[event.packageName]
                if (existing == null || event.timeStamp > existing.second) {
                    lastEvent[event.packageName] = type to event.timeStamp
                }
            }
        }

        // The currently-visible app is the one whose last recorded event is MOVE_TO_FOREGROUND
        return lastEvent
            .filter { (_, v) -> v.first == UsageEvents.Event.MOVE_TO_FOREGROUND }
            .maxByOrNull { (_, v) -> v.second }
            ?.key
    }

    /**
     * Returns total foreground time (ms) per package over the last [minutes].
     */
    fun usageTotals(minutes: Int = 60): Map<String, Long> {
        val end   = System.currentTimeMillis()
        val start = end - (minutes * 60_000L)
        return usageStats
            .queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
            .associate { it.packageName to it.totalTimeInForeground }
    }

    /**
     * Classifies a package as "brainrot", "educational", or "neutral".
     */
    fun classifyPackage(packageName: String): String {
        val lower = packageName.lowercase()
        return when {
            isSocialMedia(lower) -> "brainrot"
            lower.contains("edu") || lower.contains("learn") || lower.contains("khan") -> "educational"
            else -> "neutral"
        }
    }

    fun isSocialMedia(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return lower in socialMediaPackages ||
                socialMediaKeywords.any { lower.contains(it) }
    }

    /**
     * Returns `true` if PACKAGE_USAGE_STATS has been granted by the user.
     */
    fun hasPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
