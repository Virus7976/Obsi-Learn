package app.obsilearn.obsidian

import app.obsi.core.data.Transcripts

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import app.obsi.core.data.AppSettings
import app.obsi.core.data.ClipTemplate
import app.obsi.core.data.Line
import app.obsilearn.data.SavedVideo
import app.obsi.core.data.TemplateProperty
import java.time.ZonedDateTime



/** How ObsiLearn writes a lesson's or a file's note. What every Obsi app writes the same way is in core's [NoteKit]. */
object NoteBuilder : NoteShape<SavedVideo> {
    /** Opens the lesson in ObsiLearn at that second. */
    fun timeLink(id: String, sec: Double) = "obsilearn://lesson/$id?t=${sec.toInt()}"

    /** A highlight's link: a lesson at its second, or a file at its word, which the file opens at. */
    fun placeLink(video: SavedVideo, at: Double) =
        if (video.meta.isFile) "obsilearn://file/${video.meta.id}?t=${at.toInt()}" else timeLink(video.meta.id, at)

    /** A highlight's place in words: "25:34" in a lesson, "40% in" in a file. */
    fun place(video: SavedVideo, at: Double) = app.obsilearn.data.placeLabel(video.meta, at)

    /** The colour is a coloured circle right after the opening marks, then the text. */
    fun styled(h: app.obsi.core.data.Highlight, settings: AppSettings): String = NoteKit.styled(h, settings)

    /**
     * A lesson's highlight has its time under it: > [25:34](link). A file's highlight names its place on an
     * arrow link, the way ObsiRead writes one: > ==words== [40% in ↗](link). A place like "40% in" is not a
     * time, so Clips reads it from the arrow link and keeps the link, the place and your note.
     */
    fun highlightEntry(video: SavedVideo, h: app.obsi.core.data.Highlight, settings: AppSettings): String {
        val place = place(video, h.startSec)
        val link = placeLink(video, h.startSec)
        if (!video.meta.isFile) return NoteKit.entry(h, video.highlights, settings, place, link)
        val format = fileFormat(settings.highlightFormat)
        // A format of your own with no arrow link stays as you wrote it.
        if ("[↗]({link})" !in format) return NoteKit.entry(h, video.highlights, settings, place, link)
        return NoteKit.entry(h, video.highlights, settings.copy(highlightFormat = format), place, link, chapter = place)
    }

    /** [format] with its "[{time}]({link})" made an arrow link on the quote's own line. Unchanged when it has none. */
    fun fileFormat(format: String): String = format
        .replace(Regex("""\r?\n> ?\[\{time\}\]\(\{link\}\)"""), " [↗]({link})")
        .replace("[{time}]({link})", "[↗]({link})")

    override fun itemId(item: SavedVideo) = item.meta.id
    override fun highlightsOf(item: SavedVideo) = item.highlights
    override fun entry(item: SavedVideo, h: app.obsi.core.data.Highlight, settings: AppSettings) = highlightEntry(item, h, settings)
    override fun wordsOf(item: SavedVideo) = vocabFor(item)

    /** Every saved word, from every Obsi app. The app sets it when it starts. */
    @Volatile var vocab: () -> List<app.obsi.core.data.VocabWord> = { emptyList() }

    /** The words saved while watching [video]. */
    fun vocabFor(video: SavedVideo) = app.obsi.core.obsidian.VocabNote.from(runCatching { vocab() }.getOrDefault(emptyList()), video.meta.id)

    /** The highlights, then the words you saved from it under a Vocabulary heading. */
    fun highlightsMarkdown(video: SavedVideo, settings: AppSettings): String =
        NoteKit.highlightsMarkdown(video.meta.id, video.highlights, settings, vocabFor(video)) { highlightEntry(video, it, settings) }

    /** The names given to the voices of an item, by its id. The app sets it when it starts. */
    @Volatile var speakerNames: (String) -> Map<String, String> = { emptyMap() }

    /** The transcript for the note: one paragraph per line, a new one at each change of voice, names in bold when known. */
    fun transcriptMarkdown(video: SavedVideo, lines: List<Line>): String {
        val sb = StringBuilder()
        var chapterIdx = -1
        val names = runCatching { speakerNames(video.meta.id) }.getOrDefault(emptyMap())
        for ((l, name) in TranscriptTurns.noteLines(lines, names)) {
            val ci = video.chapters.indexOfLast { it.start <= l.start + 0.5 }
            if (ci != chapterIdx && ci >= 0) {
                if (sb.isNotEmpty()) sb.append("\n\n")
                sb.append("## ").append(video.chapters[ci].title)
                chapterIdx = ci
            }
            if (sb.isNotEmpty()) sb.append("\n\n")
            sb.append("[").append(Transcripts.formatTime(l.start)).append("](")
                .append(timeLink(video.meta.id, l.start)).append(") ")
            if (name != null) sb.append("**").append(name).append(":** ")
            sb.append(l.text)
        }
        return sb.toString()
    }

    fun variables(video: SavedVideo, lines: List<Line>, settings: AppSettings, now: ZonedDateTime = ZonedDateTime.now()): Map<String, String> {
        val m = video.meta
        val highlights = highlightsMarkdown(video, settings)
        val transcript = transcriptMarkdown(video, lines)
        val content = when {
            highlights.isNotBlank() && settings.highlightBehavior == "replace-content" -> highlights
            transcript.isNotBlank() -> transcript
            else -> m.description
        }
        return mapOf(
            "title" to m.title,
            "url" to m.url,
            "videoId" to m.id,
            "author" to m.author,
            "channel" to m.author,
            "course" to m.course.ifBlank { m.author },
            "module" to m.module,
            "published" to m.published,
            "date" to now.format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            "time" to now.format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            "description" to m.description.lines().firstOrNull { it.isNotBlank() }.orEmpty().take(300),
            "fullDescription" to m.description,
            "content" to content,
            "highlights" to highlights,
            "vocabulary" to app.obsi.core.obsidian.VocabNote.section(vocabFor(video)),
            "transcript" to transcript,
            "image" to m.thumb,
            "thumbnail" to m.thumb,
            "duration" to Transcripts.formatTime(m.durationSec.toDouble()),
            "minutes" to ((m.durationSec + 30) / 60).toString(),
            "seconds" to m.durationSec.toString(),
            "highlightCount" to video.highlights.size.toString(),
            "chapters" to video.chapters.joinToString(",") { it.title },
            "tags" to video.tags.joinToString(","),
            "category" to video.category,
            "embed" to "",
            "domain" to "obsilearn",
            "site" to "ObsiLearn",
            "words" to content.split(Regex("\\s+")).count { it.isNotBlank() }.toString(),
        )
    }

    /**
     * Adds the always-on tags and properties to a template's properties.
     * A template value that is already filled in is kept. Tags are joined, never replaced.
     */
    fun withAutos(base: List<TemplateProperty>, autoTags: List<String>, autoProps: List<TemplateProperty>): List<TemplateProperty> =
        NoteKit.withAutos(base, autoTags, autoProps)

    fun build(
        template: ClipTemplate,
        video: SavedVideo,
        lines: List<Line>,
        settings: AppSettings,
        valueOverrides: Map<String, String> = emptyMap(),
        nameOverride: String? = null,
        folderOverride: String? = null,
        vaultOverride: String? = null,
    ): BuiltNote = NoteKit.build(template, variables(video, lines, settings), settings, video.meta.id, valueOverrides, nameOverride, folderOverride, vaultOverride)

    /** Obsidian's Automatic: the value decides the type. */
    fun inferType(value: String): String = NoteKit.inferType(value)

    fun splitList(value: String): List<String> = NoteKit.splitList(value)

    fun yaml(p: BuiltProperty): String = NoteKit.yaml(p)
}
