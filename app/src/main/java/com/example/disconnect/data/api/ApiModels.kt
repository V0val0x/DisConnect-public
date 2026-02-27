package com.example.disconnect.data.api

import com.google.gson.annotations.SerializedName

// ── Sync ──────────────────────────────────────────────────────────────────────

data class SyncRequest(
    @SerializedName("device_id")       val deviceId: String,
    @SerializedName("app_name")        val appName: String,
    @SerializedName("duration_sec")    val durationSec: Int,
    @SerializedName("content_label")   val contentLabel: String,   // "brainrot" | "neutral" | "educational" | "toxic"
    @SerializedName("zone")            val zone: String = "home",  // F5
    @SerializedName("content_snippet") val contentSnippet: String? = null  // NEW
)

data class SyncResponse(
    @SerializedName("status")       val status: String,
    @SerializedName("block_active") val blockActive: Boolean,
    @SerializedName("message")      val message: String,
    @SerializedName("points")       val points: Int = 0,    // F4
    @SerializedName("zone")         val zone: String = "home" // F5
)

// ── Report ────────────────────────────────────────────────────────────────────

data class AppStat(
    @SerializedName("app_name")      val appName: String,
    @SerializedName("total_sec")     val totalSec: Int,
    @SerializedName("content_label") val contentLabel: String
)

data class ReportResponse(
    @SerializedName("child_id")              val childId: String,
    @SerializedName("total_brainrot_sec")    val totalBrainrotSec: Int,
    @SerializedName("total_educational_sec") val totalEducationalSec: Int,
    @SerializedName("total_neutral_sec")     val totalNeutralSec: Int,
    @SerializedName("apps")                  val apps: List<AppStat>,
    @SerializedName("wellness_tip")          val wellnessTip: String,
    @SerializedName("block_active")          val blockActive: Boolean,
    @SerializedName("alerts")               val alerts: List<PermissionAlertItem> = emptyList(),
    @SerializedName("zone")                  val zone: String = "home"  // F5
)

// ── Permission alerts ─────────────────────────────────────────────────────────

data class PermissionAlertRequest(
    @SerializedName("device_id")   val deviceId: String,
    @SerializedName("permission")  val permission: String  // "usage_stats" | "accessibility" | "vpn"
)

data class PermissionAlertItem(
    @SerializedName("permission") val permission: String,
    @SerializedName("ts")         val ts: Double           // Unix timestamp
)

// ── Block toggle ──────────────────────────────────────────────────────────────

data class ToggleBlockRequest(
    @SerializedName("child_id") val childId: String,
    @SerializedName("block")    val block: Boolean? = null
)

data class ToggleBlockResponse(
    @SerializedName("child_id")     val childId: String,
    @SerializedName("block_active") val blockActive: Boolean,
    @SerializedName("message")      val message: String
)

// ── Settings ──────────────────────────────────────────────────────────────────

data class SettingsResponse(
    @SerializedName("child_id")          val childId: String,
    @SerializedName("block_active")      val blockActive: Boolean,
    @SerializedName("guarded_packages")  val guardedPackages: List<String> = emptyList()  // F6
)

// ── F4: Wellness points ───────────────────────────────────────────────────────

data class PointsLogEntry(
    @SerializedName("delta") val delta: Int,
    @SerializedName("app")   val app: String,
    @SerializedName("ts")    val ts: Double
)

data class PointsResponse(
    @SerializedName("child_id") val childId: String,
    @SerializedName("points")   val points: Int,
    @SerializedName("log")      val log: List<PointsLogEntry> = emptyList()
)

// ── F6: Guarded apps management ───────────────────────────────────────────────

data class GuardedAppsRequest(
    @SerializedName("packages") val packages: List<String>
)

// ── Content log ───────────────────────────────────────────────────────────────

data class ContentEntry(
    @SerializedName("ts")            val ts: Double,  // time.time() returns float — must be Double
    @SerializedName("app_name")      val appName: String,
    @SerializedName("content_label") val contentLabel: String,
    @SerializedName("snippet")       val snippet: String
)

data class ContentLogResponse(
    @SerializedName("child_id") val childId: String,
    @SerializedName("entries")  val entries: List<ContentEntry>
)
