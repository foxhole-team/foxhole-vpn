package com.foxhole.vpn.appupdates

internal fun vpnAppUpdateChecksumMatches(checksums: String, apkName: String, expectedDigest: String): Boolean {
    if (expectedDigest.length != 64 || expectedDigest.any { it !in "0123456789abcdefABCDEF" }) return false
    var matches = 0
    checksums.lineSequence().forEach { line ->
        if (line.isBlank()) return@forEach
        if (!line.hasDigestPrefix()
        ) {
            return false
        }
        if (line.substring(66) == apkName) {
            matches++
            if (!line.take(64).equals(expectedDigest, ignoreCase = true)) return false
        }
    }
    return matches == 1
}

private fun String.hasDigestPrefix(): Boolean {
    if (length < 67 || this[64] != ' ' || this[65] !in " *") return false
    return (0 until 64).all { this[it] in "0123456789abcdefABCDEF" }
}
