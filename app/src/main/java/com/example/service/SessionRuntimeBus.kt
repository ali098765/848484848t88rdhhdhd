package com.example.service

import com.example.core.model.OverlaySettings
import com.example.core.model.PerformanceSnapshot
import com.example.core.model.SessionStatus
import com.example.core.model.TranscriptSegment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process reactive state bus connecting FayroozCaptureService, FloatingSubtitleOverlay,
 * and FayroozViewModel cleanly without leaks or Activity references.
 */
object SessionRuntimeBus {
    private val _status = MutableStateFlow(SessionStatus.IDLE)
    val status: StateFlow<SessionStatus> = _status.asStateFlow()

    private val _statusMessage = MutableStateFlow("جاهز لالتقاط صوت النظام فقط")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _segments = MutableStateFlow<List<TranscriptSegment>>(emptyList())
    val segments: StateFlow<List<TranscriptSegment>> = _segments.asStateFlow()

    private val _twoLineDisplay = MutableStateFlow("" to "")
    val twoLineDisplay: StateFlow<Pair<String, String>> = _twoLineDisplay.asStateFlow()

    private val _telemetry = MutableStateFlow(PerformanceSnapshot())
    val telemetry: StateFlow<PerformanceSnapshot> = _telemetry.asStateFlow()

    private val _overlayVisible = MutableStateFlow(false)
    val overlayVisible: StateFlow<Boolean> = _overlayVisible.asStateFlow()

    private val _pendingOverlayUpdate = MutableStateFlow<OverlaySettings?>(null)
    val pendingOverlayUpdate: StateFlow<OverlaySettings?> = _pendingOverlayUpdate.asStateFlow()

    fun updateStatus(status: SessionStatus, message: String) {
        _status.value = status
        _statusMessage.value = message
    }

    fun pushSegment(segment: TranscriptSegment, twoLines: Pair<String, String>) {
        val current = _segments.value.toMutableList()
        val idx = current.indexOfFirst { it.id == segment.id }
        if (idx >= 0) {
            current[idx] = segment
        } else {
            current.add(segment)
        }
        if (current.size > 40) {
            current.subList(0, current.size - 40).clear()
        }
        _segments.value = current
        _twoLineDisplay.value = twoLines
    }

    fun setTwoLines(lines: Pair<String, String>) {
        _twoLineDisplay.value = lines
    }

    fun updateTelemetry(snapshot: PerformanceSnapshot) {
        _telemetry.value = snapshot
    }

    fun setOverlayVisible(visible: Boolean) {
        _overlayVisible.value = visible
    }

    fun emitOverlaySettingsChanged(settings: OverlaySettings) {
        _pendingOverlayUpdate.value = settings
    }

    fun clearSegments() {
        _segments.value = emptyList()
        _twoLineDisplay.value = "" to ""
    }
}
