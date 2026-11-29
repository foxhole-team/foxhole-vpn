package com.foxhole.vpn.appupdates

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

internal fun inspectVpnApkArchive(apk: File): Set<String> = inspectVpnApkNativeLibraries(apk).keys

internal fun inspectVpnApkNativeLibraries(apk: File, requireBase: Boolean = true): Map<String, Set<String>> = try {
    ZipFile(apk).use { zip ->
        if (zip.size() !in 2..50_000) invalidArchive()
        val names = mutableSetOf<String>()
        val libraries = linkedMapOf<String, MutableSet<String>>()
        var total = 0L
        val entries = zip.entries()
        val buffer = ByteArray(64 * 1024)
        while (entries.hasMoreElements()) {
            val entry = entries.nextElement()
            val parts = entry.checkedPath(names)
            val cap = entry.checkedLimit(total)
            val header = zip.verifiedHeader(entry, cap, buffer)
            total += entry.size
            recordNativeEntry(entry, parts, header, libraries)
        }
        if ("AndroidManifest.xml" !in names) invalidArchive()
        if (requireBase && !containsBaseApp(names, libraries)) invalidArchive()
        libraries
    }
} catch (failure: VpnAppUpdateFailure) {
    throw failure
} catch (_: Exception) {
    throw VpnAppUpdateFailure(VpnAppUpdateError.VERIFICATION)
}

private fun invalidArchive(): Nothing = throw VpnAppUpdateFailure(VpnAppUpdateError.VERIFICATION)

private fun ZipEntry.checkedPath(names: MutableSet<String>): List<String> {
    val parts = name.removeSuffix("/").split('/')
    if (name.length !in 1..512 || name.startsWith('/')) invalidArchive()
    if (name.any { it in "\\:" || it.isISOControl() }) invalidArchive()
    if (parts.any { it.isEmpty() || it == "." || it == ".." }) invalidArchive()
    if (!names.add(name)) invalidArchive()
    return parts
}

private fun ZipEntry.checkedLimit(total: Long): Long {
    val cap = if (name == "AndroidManifest.xml") 2L * 1024 * 1024 else 64L * 1024 * 1024
    if (size !in 0..cap || compressedSize < 0 || crc < 0) invalidArchive()
    if (method != ZipEntry.STORED && method != ZipEntry.DEFLATED) invalidArchive()
    if (total + size > 256L * 1024 * 1024) invalidArchive()
    return cap
}

private fun ZipFile.verifiedHeader(entry: ZipEntry, cap: Long, buffer: ByteArray): ByteArray {
    val crc = CRC32()
    val header = ByteArray(20)
    var received = 0L
    getInputStream(entry).use { input ->
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            val offset = minOf(received, header.size.toLong()).toInt()
            received += count
            if (received > entry.size || received > cap) invalidArchive()
            crc.update(buffer, 0, count)
            val copied = minOf(count, header.size - offset)
            if (copied > 0) buffer.copyInto(header, offset, 0, copied)
        }
    }
    if (received != entry.size || crc.value != entry.crc) invalidArchive()
    return header
}

private fun containsBaseApp(names: Set<String>, libraries: Map<String, Set<String>>): Boolean =
    "classes.dex" in names && libraries.isNotEmpty() && libraries.values.all { "libfoxhole_native.so" in it }

internal fun vpnAppNativeHeaderMatches(abi: String, header: ByteArray, bytesRead: Int): Boolean {
    val expected = when (abi) {
        "armeabi-v7a" -> 1 to 40
        "arm64-v8a" -> 2 to 183
        "x86" -> 1 to 3
        "x86_64" -> 2 to 62
        else -> return false
    }
    return bytesRead == 20 && header.size >= 20 &&
        header.take(4) == listOf(127.toByte(), 69.toByte(), 76.toByte(), 70.toByte()) &&
        header[4].toInt() == expected.first && header[5].toInt() == 1 && header[6].toInt() == 1 &&
        ((header[18].toInt() and 255) or ((header[19].toInt() and 255) shl 8)) == expected.second
}

internal fun vpnAppRunningAbi(installedAbis: Set<String>, supportedAbis: List<String>): String? =
    supportedAbis.firstOrNull(installedAbis::contains)

internal fun vpnAppNativeProfileCompatible(runningAbi: String?, candidate: Map<String, Set<String>>, armv7: Boolean): Boolean {
    val allowed = if (armv7) setOf("armeabi-v7a") else setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
    return runningAbi != null && runningAbi in allowed && runningAbi in candidate && candidate.keys.all(allowed::contains) &&
        candidate.values.all { "libfoxhole_native.so" in it }
}

private fun recordNativeEntry(
    entry: ZipEntry,
    parts: List<String>,
    header: ByteArray,
    libraries: MutableMap<String, MutableSet<String>>,
) {
    if (parts[0] == "lib" && entry.name.endsWith(".so")) {
        val count = minOf(entry.size, header.size.toLong()).toInt()
        if (parts.size != 3 || !vpnAppNativeHeaderMatches(parts[1], header, count)) invalidArchive()
        if (!libraries.getOrPut(parts[1]) { linkedSetOf() }.add(parts[2])) invalidArchive()
    }
}
