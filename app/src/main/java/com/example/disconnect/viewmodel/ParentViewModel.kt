package com.example.disconnect.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.disconnect.data.PreferencesManager
import com.example.disconnect.data.WellnessRepository
import com.example.disconnect.data.api.AppStat
import com.example.disconnect.data.api.ContentEntry
import com.example.disconnect.data.api.PermissionAlertItem
import com.example.disconnect.data.api.PointsLogEntry
import com.example.disconnect.data.api.ReportResponse
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ParentUiState(
    val isLoading: Boolean          = false,
    val isToggling: Boolean         = false,
    val report: ReportResponse?     = null,
    val blockActive: Boolean        = false,
    val error: String?              = null,
    val alerts: List<PermissionAlertItem> = emptyList(),
    val points: Int                 = 0,             // F4
    val pointsLog: List<PointsLogEntry> = emptyList(), // F4
    val childZone: String           = "home",        // F5
    val guardedPackages: List<String> = emptyList(), // F6
    val familyDns: Boolean          = false,         // F7
    val contentLog: List<ContentEntry> = emptyList() // Content log
)

class ParentViewModel(
    private val repository: WellnessRepository,
    private val childId: String,
    private val appContext: Context
) : ViewModel() {

    private val prefs = PreferencesManager(appContext)

    private val _uiState = MutableStateFlow(ParentUiState())
    val uiState: StateFlow<ParentUiState> = _uiState.asStateFlow()

    init {
        loadReport()
        loadPoints()         // F4
        loadGuardedApps()    // F6
        collectFamilyDns()   // F7
    }

    fun loadReport() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            repository.getReport(childId)
                .onSuccess { report ->
                    _uiState.update {
                        it.copy(
                            isLoading   = false,
                            report      = report,
                            blockActive = report.blockActive,
                            alerts      = report.alerts,
                            childZone   = report.zone  // F5
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = e.message ?: "Could not reach server"
                        )
                    }
                }
            loadContentLog()
        }
    }

    fun loadContentLog() {
        viewModelScope.launch {
            repository.getContentLog(childId).onSuccess { resp ->
                _uiState.update { it.copy(contentLog = resp.entries) }
            }
        }
    }

    fun setBlock(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isToggling = true) }
            repository.toggleBlock(childId, enabled)
                .onSuccess { resp ->
                    _uiState.update {
                        it.copy(isToggling = false, blockActive = resp.blockActive)
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(isToggling = false, error = e.message ?: "Toggle failed")
                    }
                }
        }
    }

    // F4 — load wellness points
    fun loadPoints() {
        viewModelScope.launch {
            repository.getPoints(childId)
                .onSuccess { resp ->
                    _uiState.update { it.copy(points = resp.points, pointsLog = resp.log) }
                }
        }
    }

    // F6 — load guarded apps
    fun loadGuardedApps() {
        viewModelScope.launch {
            repository.getSettings(childId)
                .onSuccess { settings ->
                    _uiState.update { it.copy(guardedPackages = settings.guardedPackages) }
                }
        }
    }

    // F6 — update guarded apps on server
    fun setGuardedApps(packages: List<String>) {
        viewModelScope.launch {
            repository.setGuardedApps(childId, packages)
                .onSuccess {
                    _uiState.update { it.copy(guardedPackages = packages) }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(error = e.message ?: "Could not update app rules") }
                }
        }
    }

    // F7 — observe familyDns from DataStore
    private fun collectFamilyDns() {
        viewModelScope.launch {
            prefs.familyDnsFlow.collect { enabled ->
                _uiState.update { it.copy(familyDns = enabled) }
            }
        }
    }

    // F7 — toggle familyDns
    fun setFamilyDns(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setFamilyDns(enabled)
        }
    }

    // GDPR — right to erasure
    fun deleteChildData() {
        viewModelScope.launch {
            repository.deleteChildData(childId)
                .onSuccess {
                    _uiState.update {
                        it.copy(report = null, contentLog = emptyList(), pointsLog = emptyList(), points = 0)
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(error = e.message ?: "Delete failed") }
                }
        }
    }

    fun clearError() = _uiState.update { it.copy(error = null) }

    companion object {
        fun factory(
            repository: WellnessRepository,
            childId: String,
            context: Context
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ParentViewModel(repository, childId, context) }
        }
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

fun Int.toDisplayTime(): String {
    val h = this / 3600
    val m = (this % 3600) / 60
    val s = this % 60
    return when {
        h > 0  -> "${h}h ${m}m"
        m > 0  -> "${m}m ${s}s"
        else   -> "${s}s"
    }
}

fun ReportResponse.totalSeconds(): Int =
    totalBrainrotSec + totalEducationalSec + totalNeutralSec

fun ReportResponse.brainrotFraction(): Float =
    if (totalSeconds() == 0) 0f else totalBrainrotSec.toFloat() / totalSeconds()

fun ReportResponse.educationalFraction(): Float =
    if (totalSeconds() == 0) 0f else totalEducationalSec.toFloat() / totalSeconds()
