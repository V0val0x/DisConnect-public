package com.example.disconnect.data

import com.example.disconnect.data.api.ContentLogResponse
import com.example.disconnect.data.api.DisConnectApi
import com.example.disconnect.data.api.GuardedAppsRequest
import com.example.disconnect.data.api.PermissionAlertRequest
import com.example.disconnect.data.api.PointsResponse
import com.example.disconnect.data.api.ReportResponse
import com.example.disconnect.data.api.RetrofitClient
import com.example.disconnect.data.api.SettingsResponse
import com.example.disconnect.data.api.SyncRequest
import com.example.disconnect.data.api.SyncResponse
import com.example.disconnect.data.api.ToggleBlockRequest
import com.example.disconnect.data.api.ToggleBlockResponse

class WellnessRepository(private val serverIp: String) {

    private val api: DisConnectApi get() = RetrofitClient.getApi(serverIp)

    suspend fun sync(
        deviceId: String,
        appName: String,
        durationSec: Int,
        contentLabel: String,
        zone: String = "home",          // F5
        contentSnippet: String? = null  // NEW
    ): Result<SyncResponse> = runCatching {
        api.sync(SyncRequest(deviceId, appName, durationSec, contentLabel, zone, contentSnippet))
    }

    suspend fun getReport(childId: String): Result<ReportResponse> = runCatching {
        api.getReport(childId)
    }

    suspend fun toggleBlock(childId: String, block: Boolean): Result<ToggleBlockResponse> =
        runCatching {
            api.toggleBlock(ToggleBlockRequest(childId = childId, block = block))
        }

    suspend fun getSettings(childId: String): Result<SettingsResponse> = runCatching {
        api.getSettings(childId)
    }

    suspend fun postPermissionAlert(deviceId: String, permission: String): Result<Unit> =
        runCatching {
            api.postPermissionAlert(PermissionAlertRequest(deviceId, permission))
            Unit
        }

    // F4 — Wellness points
    suspend fun getPoints(childId: String): Result<PointsResponse> = runCatching {
        api.getPoints(childId)
    }

    // Content log
    suspend fun getContentLog(childId: String): Result<ContentLogResponse> = runCatching {
        api.getContentLog(childId)
    }

    // F6 — Guarded apps management
    suspend fun setGuardedApps(childId: String, packages: List<String>): Result<Unit> =
        runCatching {
            api.setGuardedApps(childId, GuardedAppsRequest(packages))
            Unit
        }

    // GDPR — right to erasure
    suspend fun deleteChildData(childId: String): Result<Unit> = runCatching {
        api.deleteChildData(childId)
        Unit
    }

    /** Returns null on success, or the error message string on failure. */
    suspend fun pingWithReason(): String? = try {
        if (api.health()["status"] == "ok") null
        else "Unexpected server response"
    } catch (e: Exception) {
        e.message ?: e.javaClass.simpleName
    }

    suspend fun ping(): Boolean = pingWithReason() == null
}
