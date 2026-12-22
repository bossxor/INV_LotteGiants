package com.bossxor.lottegiants.data

import java.io.File
import java.io.IOException

/** Own only files in this app's update cache. A handed-off APK is immutable. */
internal class UpdateApkFiles(private val cacheDir: File) {
    private val stagedName = Regex("update-[A-Za-z0-9_-]+\\.apk")

    private fun safeDirectory(): File? = runCatching {
        val expected = File(cacheDir.canonicalFile, "updates")
        expected.takeIf { it.canonicalFile == it }
    }.getOrNull()

    fun createDownload(): File {
        val dir = safeDirectory() ?: throw IOException("업데이트 폴더를 확인할 수 없습니다.")
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) {
            throw IOException("업데이트 폴더를 만들 수 없습니다.")
        }
        return File.createTempFile("update-", ".apk", dir)
    }

    fun pendingFile(path: String): File? {
        val requested = File(path)
        if (!requested.isAbsolute || (requested.name != "update.apk" && !stagedName.matches(requested.name))) {
            return null
        }
        val dir = safeDirectory() ?: return null
        return runCatching {
            val canonical = requested.canonicalFile
            canonical.takeIf {
                requested.parentFile?.canonicalFile == dir &&
                    canonical.parentFile == dir && canonical.name == requested.name
            }
        }.getOrNull()
    }

    fun isCompleteDownload(file: File, expectedLength: Long): Boolean {
        val owned = pendingFile(file.path) ?: return false
        if (!stagedName.matches(owned.name) || !owned.isFile) return false
        val length = owned.length()
        return length >= 1_024L && (expectedLength < 0 || length == expectedLength)
    }

    /** Only call before this candidate has become pending or entered Android's installer. */
    fun discardDownload(file: File) {
        val owned = pendingFile(file.path) ?: return
        if (stagedName.matches(owned.name) && owned.isFile) owned.delete()
    }
}
