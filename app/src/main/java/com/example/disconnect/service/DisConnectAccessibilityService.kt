package com.example.disconnect.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Accessibility service that provides overlay-based exit protection for child mode.
 *
 * ## What it does
 * When the service detects that a social-media app has moved to the foreground
 * (via [AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED]), it shows a fullscreen
 * overlay reminding the child that monitoring is active. The overlay contains a
 * "Go Back" button that re-launches the parent's chosen activity / home screen.
 *
 * ## F2 — Soft-block countdown
 * When blockActive transitions false → true, a 5-minute countdown is shown.
 * After the timer expires, the overlay switches to a hard-block message.
 *
 * ## F6 — Mutable guardedPackages
 * GUARDED_PACKAGES is now a MutableStateFlow so WellnessMonitorService can
 * update the set from server settings without restarting the service.
 */
class DisConnectAccessibilityService : AccessibilityService() {

    companion object {
        /** Live service reference so other components can check if it's enabled. */
        private val _isEnabled = MutableStateFlow(false)
        val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

        /** Set by WellnessMonitorService after each sync; gates the hard-block overlay. */
        val blockActive = MutableStateFlow(false)

        /** Text extracted from the active window's UI tree; updated on every content/state event. */
        val windowText = MutableStateFlow("")

        /**
         * F2 — Epoch ms when soft-block grace period expires.
         * 0 = no soft block active; WellnessMonitorService writes this when block activates.
         */
        val softBlockEndMs = MutableStateFlow(0L)

        /** F6 — Social-media packages that trigger the overlay (mutable for remote config). */
        val guardedPackages = MutableStateFlow(setOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.instagram.android",
            "com.snapchat.android",
            "com.twitter.android",
            "com.x.android",
            "com.facebook.katana",
            "com.google.android.youtube",
        ))

        private const val SOFT_BLOCK_DURATION_MS = 5 * 60 * 1000L  // F2: 5-minute grace period
    }

    private var overlayView: View? = null
    private var overlayMessageView: TextView? = null
    private lateinit var windowManager: WindowManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var countdownJob: Job? = null

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        _isEnabled.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        _isEnabled.value = false
        removeOverlay()
        return super.onUnbind(intent)
    }

    override fun onInterrupt() {
        removeOverlay()
    }

    override fun onDestroy() {
        _isEnabled.value = false
        removeOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }

    // ── Event handling ────────────────────────────────────────────────────────

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return

        // Update window text on any content/state change for real-time classification
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            windowText.value = extractWindowText()
        }

        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        // If block is not active, dismiss any lingering overlay and do nothing
        if (!blockActive.value) {
            removeOverlay()
            return
        }

        val pkg = event.packageName?.toString() ?: return

        if (pkg in guardedPackages.value) {
            showOverlay(pkg)
        } else if (pkg == applicationContext.packageName || pkg == "android") {
            // User navigated to our app or system UI — safe to remove overlay
            removeOverlay()
        }
    }

    private fun extractWindowText(): String {
        val root = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        fun traverse(node: AccessibilityNodeInfo?) {
            node ?: return
            node.text?.let { sb.append(it).append(' ') }
            node.contentDescription?.let { sb.append(it).append(' ') }
            for (i in 0 until node.childCount) traverse(node.getChild(i))
        }
        traverse(root)
        root.recycle()
        return sb.toString()
    }

    // ── Overlay ───────────────────────────────────────────────────────────────

    private fun showOverlay(blockedPackage: String) {
        if (overlayView != null) return   // already showing

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        // F2 — determine initial message based on soft-block state
        val now = System.currentTimeMillis()
        val softEnd = softBlockEndMs.value
        val isSoftBlock = softEnd > now

        // Build overlay programmatically (no XML layout file needed)
        val container = FrameLayout(this).apply {
            setBackgroundColor(
                if (isSoftBlock) 0xF2002266.toInt()   // dark blue for soft block
                else             0xF2220000.toInt()    // dark red for hard block
            )
        }

        val message = TextView(this).apply {
            text     = if (isSoftBlock) buildCountdownText(softEnd - now)
                       else "🚫  Blocked by parent\n\nThis app has been restricted."
            textSize = 22f
            gravity  = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(64, 64, 64, 32)
        }
        overlayMessageView = message

        val goHome = Button(this).apply {
            text = "Go Home"
            textSize = 16f
            setBackgroundColor(0xFFB00020.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(48, 24, 48, 24)
            setOnClickListener {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }

        val layout = FrameLayout(this)
        val column = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity     = Gravity.CENTER
        }
        column.addView(message)
        column.addView(goHome)
        container.addView(column)
        layout.addView(container)

        overlayView = layout
        try {
            windowManager.addView(layout, params)
        } catch (_: Exception) {
            overlayView = null
            overlayMessageView = null
            return
        }

        // F2 — start countdown coroutine if in soft-block phase
        if (isSoftBlock) {
            startCountdown(container)
        }
    }

    /**
     * F2 — Coroutine that ticks once per second, updating the overlay text.
     * When the grace period expires, switches to hard-block appearance.
     */
    private fun startCountdown(container: FrameLayout) {
        countdownJob?.cancel()
        countdownJob = serviceScope.launch {
            while (true) {
                delay(1_000)
                val remaining = softBlockEndMs.value - System.currentTimeMillis()
                if (remaining <= 0) {
                    // Grace period over — switch to hard block
                    overlayMessageView?.text = "🚫  Blocked by parent\n\nThis app has been restricted."
                    container.setBackgroundColor(0xF2220000.toInt())
                    countdownJob = null
                    break
                }
                overlayMessageView?.text = buildCountdownText(remaining)
            }
        }
    }

    private fun buildCountdownText(remainingMs: Long): String {
        val totalSecs = (remainingMs / 1000).coerceAtLeast(0)
        val mins = totalSecs / 60
        val secs = totalSecs % 60
        return "🕐  Social media blocked in %d:%02d\n\nTake a break and come back later.".format(mins, secs)
    }

    private fun removeOverlay() {
        countdownJob?.cancel()
        countdownJob = null
        overlayMessageView = null
        overlayView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) {}
            overlayView = null
        }
    }
}
