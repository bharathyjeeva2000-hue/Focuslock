package com.focuslock.app.domain.model

enum class SessionRunState {
    IDLE,
    RUNNING,
    PAUSED
}

data class ActiveSessionState(
    val packageName: String = "",
    val appName: String = "",
    val totalDurationSeconds: Int = 0,
    val remainingMillis: Long = 0L,
    val sessionNumberToday: Int = 0,
    val sessionsAllowedToday: Int = 0,
    val state: SessionRunState = SessionRunState.IDLE
) {
    val remainingSeconds: Int
        get() = ((remainingMillis + 999L) / 1000L).toInt().coerceAtLeast(0)

    val progressFraction: Float
        get() = if (totalDurationSeconds <= 0) 0f
        else (remainingMillis.toFloat() / (totalDurationSeconds * 1000f)).coerceIn(0f, 1f)
}
