package com.focuslock.app.domain.time

import android.os.SystemClock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

interface TimeProvider {
    fun elapsedRealtime(): Long
    fun currentTimeMillis(): Long
    fun zoneId(): ZoneId

    fun todayDateString(): String {
        return Instant.ofEpochMilli(currentTimeMillis())
            .atZone(zoneId())
            .toLocalDate()
            .toString()
    }

    fun millisUntilNextLocalMidnight(): Long {
        val zone = zoneId()
        val now = ZonedDateTime.ofInstant(Instant.ofEpochMilli(currentTimeMillis()), zone)
        val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(zone)
        return (nextMidnight.toInstant().toEpochMilli() - currentTimeMillis()).coerceAtLeast(1000L)
    }
}

class SystemTimeProvider : TimeProvider {
    override fun elapsedRealtime(): Long = SystemClock.elapsedRealtime()
    override fun currentTimeMillis(): Long = System.currentTimeMillis()
    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}
