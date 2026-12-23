package com.callbackdev.saldo.core.common.time

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Time that nobody can set: how long the phone has been on, sleep included,
 * and which start of the phone that is counted from. For the intervals that
 * protect something, where [java.time.Clock] follows whatever the settings say.
 */
interface BootClock {

    /** Milliseconds since the phone was turned on. */
    fun elapsedMillis(): Long

    /** Changes at every start of the phone: two [elapsedMillis] compare only within the same one. */
    fun bootCount(): Int
}

class SystemBootClock @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BootClock {

    override fun elapsedMillis(): Long = SystemClock.elapsedRealtime()

    override fun bootCount(): Int = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
}
