package com.metroreader.core.vfs

import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class VPathAndArchiveTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `VPath normalizes slashes and dots`() {
        assertEquals("src/main/App.kt", VPath.parse("/src//./main/App.kt").value)
        assertEquals("", VPath.parse("/").value)
        assertTrue(VPath.parse("").isRoot)
    }

    @Test(expected = SecurityException::class)
    fun `VPath rejects zip-slip traversal`() {
        VPath.parse("foo/../../etc/passwd")
    }

    @Test(expected = SecurityException::class)
    fun `VPath rejects nul bytes`() {
        VPath.parse("foo\u0000bar.kt")
    }

    @Test
    fun `VPath resolveLink resolves relative paths and blocks escaping root`() {
        val dir = VPath.parse("docs/guides")
        assertEquals("docs/README.md", VPath.resolveLink(dir, "../README.md")?.value)
        assertEquals("docs/guides/intro.md", VPath.resolveLink(dir, "./intro.md")?.value)
        assertNull(VPath.resolveLink(dir, "../../../secret.txt"))
    }

    @Test
    fun `NaturalSort orders directories first and numbers naturally`() {
        val entries = listOf(
            VEntry(VPath.parse("file10.kt"), "file10.kt", false, 1, null),
            VEntry(VPath.parse("file2.kt"), "file2.kt", false, 1, null),
            VEntry(VPath.parse("z_dir"), "z_dir", true, null, null)
        ).sortedWith(NaturalSort.entryComparator)
        assertEquals(listOf("z_dir", "file2.kt", "file10.kt"), entries.map { it.name })
    }

    @Test
    fun `ZipFs auto-collapses single GitHub root, skips zip-slip, and keeps nested archives as files`() = runTest {
        val zipFile = tempFolder.newFile("repo-main.zip")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("repo-main/README.md"))
            zos.write("# Hello Metro\n".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("repo-main/src/Main.kt"))
            zos.write("fun main() {}\n".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("repo-main/libs/nested.zip"))
            zos.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
            zos.closeEntry()

            // Malicious entry should be ignored safely
            zos.putNextEntry(ZipEntry("../../evil.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }

        val fs = ZipFs.openFile(zipFile, rootId = "zip-test")
        assertEquals("repo-main", fs.collapsedRootName)

        val rootEntries = fs.list(VPath.ROOT)
        assertEquals(listOf("libs", "src", "README.md"), rootEntries.map { it.name })
        assertTrue(rootEntries[0].isDirectory)
        assertFalse(rootEntries[2].isDirectory)

        val nested = fs.stat(VPath.parse("libs/nested.zip"))
        assertNotNull(nested)
        assertFalse(nested!!.isDirectory)

        val readme = fs.open(VPath.parse("README.md")).use { src ->
            src.openStream().bufferedReader().readText()
        }
        assertEquals("# Hello Metro\n", readme)
        assertNull(fs.stat(VPath.parse("evil.txt")))
        fs.close()
    }

    @Test
    fun `TarGzFs auto-collapses single root and reads entries`() = runTest {
        val tgzFile = tempFolder.newFile("repo.tar.gz")
        val cacheDir = tempFolder.newFolder("cache")
        val cacheManager = ArchiveCacheManager(cacheDir)

        TarArchiveOutputStream(GzipCompressorOutputStream(tgzFile.outputStream())).use { tar ->
            val content = "println(\"hi\")\n".toByteArray()
            val entry = TarArchiveEntry("myrepo-v1/src/Hello.kt").apply {
                size = content.size.toLong()
            }
            tar.putArchiveEntry(entry)
            tar.write(content)
            tar.closeArchiveEntry()
        }

        val fs = TarGzFs.openFile(tgzFile, rootId = "tgz-test", cacheManager = cacheManager)
        assertEquals("myrepo-v1", fs.collapsedRootName)

        val srcEntry = fs.stat(VPath.parse("src/Hello.kt"))
        assertNotNull(srcEntry)
        val text = fs.open(VPath.parse("src/Hello.kt")).use { src ->
            src.openStream().bufferedReader().readText()
        }
        assertEquals("println(\"hi\")\n", text)
        fs.close()
    }
}
