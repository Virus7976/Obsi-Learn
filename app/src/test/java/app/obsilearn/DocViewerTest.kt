package app.obsilearn

import app.obsilearn.data.DocText
import app.obsilearn.data.FileCache
import app.obsilearn.data.Lesson
import app.obsilearn.data.Resource
import app.obsilearn.data.mainFileOf
import app.obsilearn.ui.zipFind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The lesson file viewer: its caches, what it reads, zips, and when a reading lesson is read. */
class DocViewerTest {
    @Test fun pictureFolderStaysWhenTheFileIsOpenedAgain() {
        val f = File.createTempFile("book", ".pdf")
        f.writeText("not really a pdf, but a file of a size")
        f.setLastModified(1_000_000L)
        val before = DocText.picturesFolder(f)
        // The file cache touches a file each time it is opened.
        f.setLastModified(2_000_000L)
        assertEquals(before, DocText.picturesFolder(f))
        f.appendText(" changed")
        assertTrue(before != DocText.picturesFolder(f))
        f.delete()
    }

    @Test fun mediaAndHugeFilesAreNotReadForText() {
        assertFalse(DocText.mayBeText("mp4", 1000))
        assertFalse(DocText.mayBeText("iso", 1000))
        assertFalse(DocText.mayBeText("xyz", DocText.MAX_SCAN + 1))
        assertTrue(DocText.mayBeText("xyz", 1000))
        val f = File.createTempFile("clip", ".mp4")
        f.writeText("plain words that would read as text if it were looked at")
        assertNull(DocText.build(f, "mp4"))
        f.delete()
    }

    @Test fun mainFileIsThePageElseTheFirstFile() {
        val r = listOf(Resource("A", "uri:a", "pdf"), Resource("B", "uri:b", "docx"))
        assertEquals("uri:p", mainFileOf(Lesson("1", "One", page = "uri:p", resources = r)))
        assertEquals("uri:a", mainFileOf(Lesson("2", "Two", resources = r)))
        assertEquals("", mainFileOf(Lesson("3", "Three")))
    }

    @Test fun unzipGivesTheWholeFileAndUsesItAgain() {
        val dir = Files.createTempDirectory("zip").toFile()
        val zip = File(dir, "course.zip")
        ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("week 1/notes.md")); z.write("# Notes\n\nHello".toByteArray()); z.closeEntry()
        }
        val out = File(dir, "out").also { it.mkdirs() }
        val a = DocText.unzip(zip, "week 1/notes.md", out)
        assertEquals("# Notes\n\nHello", a.readText())
        assertTrue(out.listFiles().orEmpty().none { it.name.endsWith(".part") })
        assertEquals(a, DocText.unzip(zip, "week 1/notes.md", out))
        assertTrue(runCatching { DocText.unzip(zip, "missing.txt", out) }.isFailure)
        assertTrue(out.listFiles().orEmpty().none { it.name.endsWith(".part") })
        dir.deleteRecursively()
    }

    @Test fun zipFindMatchesLettersInOrderNameFirst() {
        val list = listOf(
            DocText.Entry("slides/week1.pdf", 1), DocText.Entry("notes/intro.md", 1), DocText.Entry("week2/readme.txt", 1),
        )
        assertEquals(list, zipFind(list, " "))
        assertEquals(listOf("notes/intro.md"), zipFind(list, "intr").map { it.path })
        // In the name beats in the folder.
        assertEquals("slides/week1.pdf", zipFind(list, "week").first().path)
        assertTrue(zipFind(list, "zzz").isEmpty())
    }

    @Test fun pictureFoldersAreTrimmedOldestFirst() {
        val root = Files.createTempDirectory("pics").toFile()
        val old = File(root, "old").also { it.mkdirs() }
        val new = File(root, "new").also { it.mkdirs() }
        File(old, "p1.jpg").writeBytes(ByteArray(600))
        File(new, "p1.jpg").writeBytes(ByteArray(600))
        old.setLastModified(1_000_000L)
        new.setLastModified(2_000_000L)
        FileCache.trimFolders(root, max = 1000)
        assertFalse(old.exists())
        assertTrue(new.exists())
        root.deleteRecursively()
    }
}
