package com.focuslock.app.domain.model

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isProtected: Boolean
)
