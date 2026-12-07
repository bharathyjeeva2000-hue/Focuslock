package com.focuslock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.focuslock.app.FocusLockApplication
import com.focuslock.app.domain.model.BlockEvent
import com.focuslock.app.ui.blocking.BlockingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FocusAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var blockCollectorJob: Job? = null

    private val ignoredTransientPackages = setOf(
        "com.android.systemui",
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = application as FocusLockApplication
        FocusMonitorService.start(this)

        blockCollectorJob?.cancel()
        blockCollectorJob = serviceScope.launch {
            app.sessionEngine.blockEvents.collect { blockEvent ->
                enforceStrictBlock(blockEvent)
            }
        }

        serviceScope.launch {
            val recentPkg = app.usageStatsChecker.getRecentForegroundPackage()
            if (!recentPkg.isNullOrBlank()) {
                app.sessionEngine.onForegroundAppChanged(recentPkg)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = event.packageName?.toString() ?: return
        if (pkg in ignoredTransientPackages) return
        if (isInputMethodPackage(pkg)) return

        val app = application as FocusLockApplication
        serviceScope.launch {
            app.sessionEngine.onForegroundAppChanged(pkg)
        }
    }

    private fun enforceStrictBlock(blockEvent: BlockEvent) {
        performGlobalAction(GLOBAL_ACTION_HOME)

        val intent = Intent(this, BlockingActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(BlockingActivity.EXTRA_PACKAGE_NAME, blockEvent.packageName)
            putExtra(BlockingActivity.EXTRA_APP_NAME, blockEvent.appName)
            putExtra(BlockingActivity.EXTRA_TITLE_MESSAGE, blockEvent.titleMessage)
            putExtra(BlockingActivity.EXTRA_SUBTITLE_MESSAGE, blockEvent.subtitleMessage)
            putExtra(BlockingActivity.EXTRA_SESSIONS_REMAINING, blockEvent.sessionsRemainingToday)
            putExtra(BlockingActivity.EXTRA_SESSIONS_ALLOWED, blockEvent.sessionsAllowedToday)
            putExtra(BlockingActivity.EXTRA_IS_EXHAUSTED, blockEvent.isDailyLimitExhausted)
        }
        startActivity(intent)
    }

    private fun isInputMethodPackage(packageName: String): Boolean {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager ?: return false
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    override fun onInterrupt() {
    }

    override fun onDestroy() {
        blockCollectorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
