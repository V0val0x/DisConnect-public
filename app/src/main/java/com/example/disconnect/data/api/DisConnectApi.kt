package com.example.disconnect.data.api

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface DisConnectApi {

    @POST("sync")
    suspend fun sync(@Body payload: SyncRequest): SyncResponse

    @GET("parent/report/{child_id}")
    suspend fun getReport(@Path("child_id") childId: String): ReportResponse

    @POST("settings/toggle_block")
    suspend fun toggleBlock(@Body payload: ToggleBlockRequest): ToggleBlockResponse

    @GET("settings/{child_id}")
    suspend fun getSettings(@Path("child_id") childId: String): SettingsResponse

    @POST("alerts/permission")
    suspend fun postPermissionAlert(@Body payload: PermissionAlertRequest): Map<String, String>

    // F4 — Wellness points
    @GET("wellness/points/{child_id}")
    suspend fun getPoints(@Path("child_id") childId: String): PointsResponse

    // F6 — Guarded apps management
    @GET("settings/guarded_apps/{child_id}")
    suspend fun getGuardedApps(@Path("child_id") childId: String): Map<String, Any>

    @POST("settings/guarded_apps/{child_id}")
    suspend fun setGuardedApps(
        @Path("child_id") childId: String,
        @Body payload: GuardedAppsRequest
    ): Map<String, Any>

    // Content log
    @GET("parent/content/{child_id}")
    suspend fun getContentLog(@Path("child_id") childId: String): ContentLogResponse

    // GDPR — right to erasure
    @DELETE("parent/data/{child_id}")
    suspend fun deleteChildData(@Path("child_id") childId: String): Map<String, String>

    @GET("health")
    suspend fun health(): Map<String, String>
}
