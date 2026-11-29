package com.foxhole.vpn.ui

import androidx.compose.runtime.getValue

internal class BackgroundErrorNoticeGate {
    private var firstEntry = true
    private var consumed = 0L
    private var lastShown: Long? = null

    fun entered(sequence: Long) {
        // A cold launch can present the current failure. Warm resumes discard failures from the background.
        if (!firstEntry) consumed = maxOf(consumed, sequence)
        firstEntry = false
    }

    fun claim(sequence: Long, now: Long, interval: Long): Boolean {
        if (sequence <= consumed) return false
        consumed = sequence
        if (lastShown?.let { now - it < interval } == true) return false
        lastShown = now
        return true
    }
}
