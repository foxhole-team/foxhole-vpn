package com.foxhole.vpn.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import java.util.concurrent.atomic.AtomicBoolean

/** One entrance for the first visible home in this process. */
internal class GlobeEntranceGate {
    private val pending = AtomicBoolean(true)
    fun isPending(): Boolean = pending.get()
    fun claim(): Boolean = pending.compareAndSet(true, false)
}
