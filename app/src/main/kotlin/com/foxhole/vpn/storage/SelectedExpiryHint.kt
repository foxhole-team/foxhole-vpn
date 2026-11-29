package com.foxhole.vpn.storage

import android.util.AtomicFile
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal fun expiryOwnerKey(id: String): String =
    MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8)).toHexString()

internal fun reserveStartupExpiry(key: String?, selectedId: String?, restored: Boolean): Boolean =
    !restored && key != null && (selectedId == null || expiryOwnerKey(selectedId) == key)

internal class SelectedExpiryHint(directory: File) {
    private val file = AtomicFile(File(directory, "vpn-home-expiry-slot.v1"))

    fun read(nonce: ByteArray): String? = try {
        file.openRead().use { raw ->
            val input = DataInputStream(raw)
            val generation = ByteArray(12).also(input::readFully)
            val owner = ByteArray(32).also(input::readFully)
            if (input.read() == -1 && generation.contentEquals(nonce)) owner.toHexString() else null
        }
    } catch (_: IOException) { null } catch (_: SecurityException) { null }

    // The hint contains only a layout bit (file presence) and the selected profile's hash.
    // Binding it to the encrypted transaction's nonce rejects stale writes after a crash or restore.
    fun record(nonce: ByteArray, state: ProfileStoreState) {
        val selected = state.profiles.firstOrNull { it.id == state.selectedProfileId }
        try {
            if (selected == null || (selected.subscriptionExpiresAt ?: 0L) !in 1L..253402300799999L) {
                file.delete()
                return
            }
            val key = expiryOwnerKey(selected.id)
            if (read(nonce) == key) return
            val stream = file.startWrite()
            try {
                stream.write(nonce)
                stream.write(key.hexToByteArray())
                file.finishWrite(stream)
            } catch (error: IOException) {
                file.failWrite(stream)
                throw error
            }
        } catch (_: IOException) { } catch (_: SecurityException) { }
    }
}
