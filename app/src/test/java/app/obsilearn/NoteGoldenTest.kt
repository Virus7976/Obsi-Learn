package app.obsilearn

import app.obsi.core.data.AppSettings
import app.obsi.core.data.Chapter
import app.obsi.core.data.Highlight
import app.obsi.core.data.Line
import app.obsi.core.data.TemplateProperty
import app.obsi.core.data.VocabWord
import app.obsi.core.obsidian.BuiltProperty
import app.obsi.core.obsidian.ClipperImport
import app.obsilearn.data.SavedVideo
import app.obsilearn.data.VideoMeta
import app.obsilearn.obsidian.NoteBuilder
import app.obsilearn.obsidian.Updater
import java.io.File
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Notes in people's vaults are updated in place, so a note built for a video must come out exactly as the
 * app wrote it before the note code moved into core. The golden files were made by the old app code.
 * GOLDEN_WRITE=1 writes them again (only after a change to the note format is meant).
 */
class NoteGoldenTest {
    private val base = ClipperImport.apply(File("src/main/assets/default_clipper_settings.json").readText(), AppSettings())
    private val now = ZonedDateTime.of(2026, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC)

    private val video = SavedVideo(
        VideoMeta("abc12345678", "Eugenics \"debate\"", "Destiny", "First line.\nSecond line.", "2021-06-04", 3725, course = "History 101", module = "Week 2"),
        chapters = listOf(Chapter(0.0, "Intro"), Chapter(120.0, "Main part")),
        highlights = listOf(
            Highlight("b", 65.0, 70.0, "a brand new\nthought", note = "my own\nnote", color = 2, tags = listOf("idea", "big-one")),
            Highlight("a", 3.0, 4.0, "genetics and poverty", color = 1),
            Highlight("c", 125.0, 125.0, "", note = "a note while it plays", tags = listOf("song")),
            Highlight("d", 200.0, 210.0, "look at this chart", pictures = listOf("https://x.test/a b.png")),
            Highlight("e", 300.0, 305.0, "the context one", about = "Said right after\nthe break."),
        ),
        tags = listOf("history", "talk"),
        category = "Debate",
    )
    private val file = video.copy(
        meta = VideoMeta("file0000001", "Slides", "History 101", parent = "abc12345678", file = "/x/slides.pdf", ext = "pdf", words = 1000, module = "Week 2"),
        chapters = emptyList(),
        highlights = video.highlights.map { it.copy(startSec = it.startSec * 3) } + Highlight("p", 0.0, 0.0, "Picture", pictures = listOf("file:///pics/a%20b.png"), picture = true, note = "pic note"),
    )
    private val lines = listOf(Line(1.0, 4.0, "hello there"), Line(64.0, 70.0, "a brand new thought"), Line(121.0, 125.0, "second part"))

    init {
        NoteBuilder.vocab = { listOf(VocabWord("eugenics", context = "the eugenics\ndebate", sourceId = "abc12345678", meaning = "a bad idea", addedAt = 5L), VocabWord("other", sourceId = "zzz", addedAt = 6L)) }
    }
    @After fun reset() { NoteBuilder.vocab = { emptyList() } }

    private fun mask(s: String): String = s
        .replace(Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}[^\\s\"]*"), "NOW")
        .replace(java.time.LocalDate.now().toString(), "TODAY")

    private fun check(name: String, actual: String) {
        val f = File("src/test/resources/golden/$name.txt")
        if (System.getenv("GOLDEN_WRITE") == "1") { f.parentFile.mkdirs(); f.writeText(actual) }
        assertEquals(name, f.readText(Charsets.UTF_8).replace("\r\n", "\n"), actual)
    }

    private val timed = base.copy(highlightFormat = "> {text}\n> [{time}]({link})")
    private val arrow = base.copy(highlightFormat = "> {text} [↗]({link})", highlightSyntax = "plain", contextInNote = "text", highlightBehavior = "keep-content")

    @Test fun builtNotes() {
        val out = StringBuilder()
        for ((sn, s) in listOf("timed" to timed, "arrow" to arrow)) for (t in s.templates) for ((kind, video) in listOf("lesson" to video, "file" to file)) {
            out.append("=== ").append(kind).append(' ').append(sn).append(' ').append(t.name).append('\n')
            out.append(mask(NoteBuilder.build(t, video, lines, s).markdown)).append("\n\n")
            val b = NoteBuilder.build(t, video, lines, s, mapOf(t.properties.first().id to "Over"), "My name", "/A/B/", "V2")
            out.append("--- override: ").append(b.vault).append(" | ").append(b.path).append('\n').append(mask(b.markdown)).append("\n\n")
        }
        check("video-notes", out.toString())
    }

    @Test fun variables() {
        val v = NoteBuilder.variables(video, lines, timed, now)
        check("video-variables", v.entries.joinToString("\n") { "${it.key} = ${it.value}" })
        val f = NoteBuilder.variables(file, emptyList(), timed, now)
        check("file-variables", f.entries.joinToString("\n") { "${it.key} = ${it.value}" })
    }

    @Test fun mergeIntoAnOldNote() {
        val note = NoteBuilder.build(timed.templates.first(), video, lines, timed)
        val old = "---\ntitle: \"Old\"\ntags:\n  - history\n---\n\nMy own words.\n\n> ==\uD83D\uDFE1genetics and poverty==\n\n## Vocabulary\n\n- **old**\n"
        val m = Updater.merge(old, note, video, timed, replace = setOf(note.properties.first().property.id))
        check("video-merge", mask(m.text) + "\n#" + m.addedHighlights + "/" + m.addedProps)
        val again = Updater.merge(m.text, note, video, timed)
        assertEquals(false, again.changed)
        val fnote = NoteBuilder.build(timed.templates.first(), file, emptyList(), timed)
        val fm = Updater.merge(old, fnote, file, timed)
        check("file-merge", mask(fm.text) + "\n#" + fm.addedHighlights + "/" + fm.addedProps)
        // A picture alone is found in the note by its picture, so a second update adds nothing (it was added every time).
        assertEquals(false, Updater.merge(fm.text, fnote, file, timed).changed)
    }

    @Test fun yaml() {
        val ps = listOf(
            "multitext" to "a, \"b c\", #d", "multitext" to "", "date" to "2024-03-09T10:00:00Z", "date" to "", "datetime" to "2024-03-09 10:11",
            "number" to "12.5", "number" to "x", "checkbox" to "yes", "checkbox" to "no", "text" to "say \"hi\"\nthere \\ ok", "text" to "",
        )
        val out = ps.mapIndexed { i, (t, v) -> NoteBuilder.yaml(BuiltProperty(TemplateProperty("p$i", if (i == 0) "weird: key" else "key $i", "", t), t, v)) }
        check("yaml", out.joinToString("") + listOf("true", "2024-01-02", "2024-01-02T10:00:00", "-3.5", "words").joinToString(",") { NoteBuilder.inferType(it) })
    }
}
