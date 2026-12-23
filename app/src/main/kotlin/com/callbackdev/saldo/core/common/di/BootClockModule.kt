package com.callbackdev.saldo.core.common.di

import com.callbackdev.saldo.core.common.time.BootClock
import com.callbackdev.saldo.core.common.time.SystemBootClock
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Apart from [ClockModule]: a test that sets the date replaces that one, and not the time since boot. */
@Module
@InstallIn(SingletonComponent::class)
interface BootClockModule {

    @Binds
    fun bindBootClock(clock: SystemBootClock): BootClock
}
