package com.bossxor.lottegiants.data

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateApkFilesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun twoOpenDownloadsKeepTheirOwnBytesAndCleanupDoesNotAffectTheOther() {
        val files = UpdateApkFiles(temp.newFolder("cache"))
        val a = files.createDownload()
        val b = files.createDownload()
        assertNotEquals(a, b)
        a.outputStream().use { first ->
            first.write(ByteArray(1500) { 65 })
            b.outputStream().use { second ->
                second.write(ByteArray(300) { 66 })
                first.write(ByteArray(1500) { 65 })
                second.write(ByteArray(2700) { 66 })
            }
        }
        assertTrue(files.isCompleteDownload(a, 3_000))
        assertTrue(files.isCompleteDownload(b, 3_000))
        assertArrayEquals(ByteArray(3000) { 65 }, a.readBytes())
        assertArrayEquals(ByteArray(3000) { 66 }, b.readBytes())
        files.discardDownload(a)
        assertFalse(a.exists())
        assertArrayEquals(ByteArray(3000) { 66 }, b.readBytes())
    }

    @Test fun rejectsTruncationWithOrWithoutLengthAndDoesNotReuseThePath() {
        val files = UpdateApkFiles(temp.newFolder("cache"))
        val short = files.createDownload().apply { writeBytes(ByteArray(512)) }
        assertFalse(files.isCompleteDownload(short, -1))
        val partial = files.createDownload().apply { writeBytes(ByteArray(1500)) }
        assertFalse(files.isCompleteDownload(partial, 3_000))
        assertTrue(files.isCompleteDownload(partial, -1))
        assertFalse(files.isCompleteDownload(partial, 1_200))
        files.discardDownload(partial)
        assertFalse(partial.exists())
        assertNotEquals(partial, files.createDownload())
    }

    @Test fun acceptsLegacyPendingButCannotDeleteItOrAnExternalCandidate() {
        val cache = temp.newFolder("cache")
        val files = UpdateApkFiles(cache)
        val owned = files.createDownload()
        val legacy = File(cache, "updates/update.apk").apply { writeText("legacy") }
        val external = File(temp.root, "update-unrelated.apk").apply { writeText("external") }
        assertEquals(legacy.canonicalFile, files.pendingFile(legacy.absolutePath))
        assertEquals(owned.canonicalFile, files.pendingFile(owned.absolutePath))
        assertNull(files.pendingFile(external.absolutePath))
        assertNull(files.pendingFile("updates/update.apk"))
        assertNull(files.pendingFile(File(cache, "updates/unrelated.apk").absolutePath))
        files.discardDownload(external)
        files.discardDownload(legacy)
        assertEquals("external", external.readText())
        assertEquals("legacy", legacy.readText())
    }

    @Test fun rejectsSymlinkToFileOrDirectoryOutsideTheUpdateCache() {
        val cache = temp.newFolder("cache")
        val external = temp.newFolder("external")
        val files = UpdateApkFiles(cache)
        val inside = files.createDownload()
        val other = File(external, "update-link.apk").apply { writeText("external") }
        val link = File(inside.parentFile, "update-link.apk")
        val divertedCache = temp.newFolder("diverted")
        try {
            Files.createSymbolicLink(link.toPath(), other.toPath())
            Files.createSymbolicLink(File(divertedCache, "updates").toPath(), external.toPath())
        } catch (unsupported: Exception) {
            assumeNoException(unsupported)
        }

        assertNull(files.pendingFile(link.absolutePath))
        assertNull(UpdateApkFiles(divertedCache).pendingFile(File(divertedCache, "updates/update-link.apk").absolutePath))
        files.discardDownload(link)
        assertEquals("external", other.readText())
    }
}
