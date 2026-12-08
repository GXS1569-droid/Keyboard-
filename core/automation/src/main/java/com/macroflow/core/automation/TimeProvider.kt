package com.macroflow.core.automation

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

interface TimeProvider {
    fun wallClockMs(): Long
    fun elapsedRealtimeMs(): Long
    fun bootCount(): Int?
}

class AndroidTimeProvider(private val context: Context) : TimeProvider {
    override fun wallClockMs(): Long = System.currentTimeMillis()

    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()

    override fun bootCount(): Int? = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
    }.getOrNull()
}
