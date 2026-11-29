package com.foxhole.vpn.appupdates

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal interface VpnAppUpdateCache {
    fun read(): VpnAppRelease?
    fun confirmedCode(): Long?
    fun confirmCurrent(code: Long)
    fun write(release: VpnAppRelease)
    fun remove()
}

internal class FileVpnAppUpdateCache(private val file: File) : VpnAppUpdateCache {
    private val json = Json { ignoreUnknownKeys = true }

    override fun read(): VpnAppRelease? {
        if (!file.exists()) return null
        if (file.length() !in 1..(512 * 1024)) throw VpnAppUpdateFailure(VpnAppUpdateError.STORAGE)
        val body = file.readText()
        if (body.toLongOrNull() != null) return null
        val release = json.decodeFromString<VpnAppRelease>(body)
        val validManifest = release.manifest.isValid && release.sizeBytes in 1..VpnAppUpdatePolicy.MAX_APK_BYTES
        if (!validManifest ||
            !VpnAppUpdatePolicy.releaseAssetUrl(release.downloadUrl) || !VpnAppUpdatePolicy.releasePageUrl(release.releaseUrl)
        ) {
            throw VpnAppUpdateFailure(VpnAppUpdateError.STORAGE)
        }
        return release
    }

    override fun confirmedCode(): Long? =
        if (file.isFile && file.length() in 1..20) file.readText().toLongOrNull() else null

    override fun confirmCurrent(code: Long) = store(code.toString())
    override fun write(release: VpnAppRelease) = store(json.encodeToString(release))

    private fun store(body: String) {
        requireNotNull(file.parentFile).makePrivateDirectory()
        val temporary = File(file.parentFile, "${file.name}.part")
        try {
            FileOutputStream(temporary).use { output ->
                temporary.makePrivateFile()
                output.write(body.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            atomicMove(temporary, file)
        } finally { temporary.delete() }
    }

    override fun remove() { if (file.exists() && !file.delete()) throw VpnAppUpdateFailure(VpnAppUpdateError.STORAGE) }
}

internal fun File.makePrivateDirectory() {
    if (!isDirectory && !mkdirs()) throw VpnAppUpdateFailure(VpnAppUpdateError.STORAGE)
    setDirectoryAccess(allow = false, ownerOnly = false)
    setDirectoryAccess(allow = true, ownerOnly = true)
}

private fun File.setDirectoryAccess(allow: Boolean, ownerOnly: Boolean) {
    val changed = setReadable(allow, ownerOnly) && setWritable(allow, ownerOnly) && setExecutable(allow, ownerOnly)
    if (!changed) throw VpnAppUpdateFailure(VpnAppUpdateError.STORAGE)
}

internal fun atomicMove(source: File, target: File) {
    Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}
