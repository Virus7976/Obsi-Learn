package app.obsilearn.data

import android.content.Context
import android.net.Uri
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** A plain web page that lists files, as many servers show a folder (Apache, nginx, Caddy, and others). */
object WebFolder {
    private val href = Regex("""href\s*=\s*["']([^"'#?]+)["']""", RegexOption.IGNORE_CASE)

    fun list(http: OkHttpClient, s: Source, onFile: () -> Unit = {}): List<Entry> {
        val root = s.uri.trim().trimEnd('/') + "/"
        val out = ArrayList<Entry>()
        val seen = HashSet<String>()
        fun walk(url: String, path: List<String>, depth: Int) {
            if (depth > 6 || !seen.add(url)) return
            val html = http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw SourceException(SourceErrors.http(r.code, "The page"))
                r.body!!.string()
            }
            for (m in href.findAll(html)) {
                val link = m.groupValues[1]
                if (link.startsWith("..") || link == "/" || link.startsWith("mailto:")) continue
                val full = runCatching { java.net.URI(url).resolve(link).toString() }.getOrNull() ?: continue
                // Only what is under the folder you gave: no links to the parent, other folders or other sites.
                if (!full.startsWith(root) || full == url) continue
                val name = Uri.decode(full.removeSuffix("/").substringAfterLast('/'))
                if (name.isBlank() || name.startsWith(".")) continue
                if (full.endsWith("/")) walk(full, path + name, depth + 1)
                else if (name.contains('.')) { out += Entry(path + name, full); onFile() }
            }
        }
        walk(root, emptyList(), 0)
        return out.distinctBy { it.uri }
    }
}

/** A podcast or any RSS or Atom feed with audio or video files. Each item is a lesson, oldest first. */
object Feed {
    /**
     * Reads the feed. [tags] are the ETag and Last-Modified of the last read: when the feed says it has not
     * changed since, the answer is null and nothing is downloaded. [onTags] gets this read's pair.
     */
    fun course(http: OkHttpClient, s: Source, tags: Pair<String, String>? = null, onTags: (Pair<String, String>) -> Unit = {}): Course? {
        val req = Request.Builder().url(s.uri.trim()).header("User-Agent", "ObsiLearn").apply {
            tags?.first?.takeIf { it.isNotBlank() }?.let { header("If-None-Match", it) }
            tags?.second?.takeIf { it.isNotBlank() }?.let { header("If-Modified-Since", it) }
        }.build()
        val xml = http.newCall(req).execute().use { r ->
            if (r.code == 304 && tags != null) return null
            if (!r.isSuccessful) throw SourceException(SourceErrors.http(r.code, "The feed"))
            val body = r.body!!.string()
            onTags(r.header("ETag").orEmpty() to r.header("Last-Modified").orEmpty())
            body
        }
        val parsed = parse(xml)
        val lessons = parsed.items.reversed().map { it ->
            Lesson(
                // The feed's own id for the episode stays the same when its audio address changes (a new ad, a new host).
                id = Layout.id(s.id, it.guid.ifBlank { it.url }), guid = it.guid, title = it.title.ifBlank { Uri.parse(it.url).lastPathSegment.orEmpty() },
                media = it.url, kind = if (it.type.startsWith("video")) "video" else "audio", size = it.size, file = it.url.substringAfterLast('/'),
                subs = it.transcript, published = it.published, duration = it.duration, summary = it.summary, chapters = it.chapters,
            )
        }
        return Course(Layout.id(s.id, ""), s.id, parsed.title.ifBlank { s.name }, listOf(Module(Layout.id(s.id, "m"), "Episodes", lessons)), parsed.image, System.currentTimeMillis())
    }

    data class Item(
        val title: String, val url: String, val type: String, val size: Long,
        val published: Long = 0L, val duration: Int = 0, val summary: String = "",
        /** The show's own transcript of the episode (Podcasting 2.0), when it is a file the reader can use. */
        val transcript: String = "",
        /** The feed's own id for the episode (<guid>, or <id> in Atom). Blank when it has none. */
        val guid: String = "",
        /** The episode's chapters file (Podcasting 2.0, JSON). Blank when it has none. */
        val chapters: String = "",
    )
    data class Parsed(val title: String, val image: String, val items: List<Item>)

    // Made once per name: a big feed asks for each tag thousands of times.
    private val tagRx = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    private val attrRx = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    private val cdata = Regex("""^\s*<!\[CDATA\[|]]>\s*$""")
    private val transcriptRx = Regex("""<podcast:transcript\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val chaptersRx = Regex("""<podcast:chapters\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val enclosureRx = Regex("""<enclosure\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val enclosureLinkRx = Regex("""<link\b[^>]*rel\s*=\s*["']enclosure["'][^>]*>""", RegexOption.IGNORE_CASE)

    private fun tag(block: String, name: String): String =
        tagRx.getOrPut(name) { Regex("""<$name\b[^>]*>(.*?)</$name>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)) }.find(block)?.groupValues?.get(1)
            ?.replace(cdata, "")
            // Entities like &#39; and &amp; back to letters. Some feeds escape twice, so "&amp;#39;" too.
            ?.let { org.jsoup.parser.Parser.unescapeEntities(org.jsoup.parser.Parser.unescapeEntities(it, false), false) }
            ?.trim().orEmpty()

    private fun attr(tagText: String, name: String): String =
        attrRx.getOrPut(name) { Regex("""\b$name\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE) }.find(tagText)?.groupValues?.get(1)?.replace("&amp;", "&").orEmpty()

    /** The best transcript the feed gives for one episode: WebVTT first, then SRT, then the JSON form. */
    private fun transcript(block: String): String {
        val all = transcriptRx.findAll(block).map { it.value }.toList()
        fun pick(vararg types: String) = all.firstOrNull { t -> types.any { attr(t, "type").contains(it, true) } }?.let { attr(it, "url") }
        return pick("vtt") ?: pick("srt", "subrip") ?: pick("json") ?: ""
    }

    /** "Tue, 12 Nov 2024 06:00:00 +0000" or "2024-11-12T06:00:00Z" as milliseconds. 0 when it cannot be read. */
    fun date(text: String): Long {
        val t = text.trim()
        if (t.isEmpty()) return 0L
        runCatching { return java.time.ZonedDateTime.parse(t, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        runCatching { return java.time.OffsetDateTime.parse(t).toInstant().toEpochMilli() }
        // Some feeds write a zone name, like "GMT" or "PST", or leave out the day name.
        runCatching {
            val f = java.time.format.DateTimeFormatter.ofPattern("[EEE, ]d MMM yyyy HH:mm[:ss] [zzz][Z]", java.util.Locale.ENGLISH)
            return java.time.ZonedDateTime.parse(t, f).toInstant().toEpochMilli()
        }
        return 0L
    }

    /**
     * Episodes found before keep their id, so their done mark, place and highlights stay: matched by the feed's
     * own id first, then by the audio address (episodes saved before ids came from the feed). Each old id is used once.
     */
    fun keepIds(old: List<Lesson>, fresh: List<Lesson>): List<Lesson> {
        if (old.isEmpty()) return fresh
        val byGuid = old.filter { it.guid.isNotBlank() }.associateBy { it.guid }
        val byUrl = old.associateBy { it.media }
        val byId = old.associateBy { it.id }
        val used = HashSet<String>()
        return fresh.map { f ->
            val match = (if (f.guid.isNotBlank()) byGuid[f.guid] else null) ?: byId[f.id] ?: byUrl[f.media]
            if (match != null && used.add(match.id)) f.copy(id = match.id) else { used += f.id; f }
        }.distinctBy { it.id }
    }

    /** "1:02:03", "45:10" or "2710" as seconds. */
    fun duration(text: String): Int {
        val p = text.trim().split(':').mapNotNull { it.trim().toDoubleOrNull() }
        if (p.isEmpty()) return 0
        return p.fold(0.0) { acc, n -> acc * 60 + n }.toInt()
    }

    /** Text from an HTML summary: tags out, entities back to letters, spaces tidied. */
    private fun plain(html: String): String = runCatching { org.jsoup.Jsoup.parse(html).text() }.getOrDefault(html).trim()

    fun parse(xml: String): Parsed {
        val items = Regex("""<(item|entry)\b.*?</\1>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).findAll(xml).mapNotNull { m ->
            val b = m.value
            val enc = enclosureRx.find(b)?.value
                ?: enclosureLinkRx.find(b)?.value
                ?: return@mapNotNull null
            val url = attr(enc, "url").ifBlank { attr(enc, "href") }
            if (url.isBlank()) return@mapNotNull null
            Item(
                tag(b, "title"), url, attr(enc, "type"), attr(enc, "length").toLongOrNull() ?: 0L,
                published = date(tag(b, "pubDate").ifBlank { tag(b, "published") }.ifBlank { tag(b, "updated") }),
                duration = duration(tag(b, "itunes:duration")),
                summary = plain(tag(b, "itunes:summary").ifBlank { tag(b, "description") }.ifBlank { tag(b, "summary") }).take(600),
                transcript = transcript(b),
                guid = tag(b, "guid").ifBlank { tag(b, "id") },
                chapters = chaptersRx.find(b)?.value?.let { attr(it, "url") }.orEmpty(),
            )
        }.toList()
        val head = xml.substringBefore("<item").substringBefore("<entry")
        val image = Regex("""<itunes:image\b[^>]*>""", RegexOption.IGNORE_CASE).find(head)?.value?.let { attr(it, "href") }
            ?: tag(tag(head, "image"), "url")
        return Parsed(tag(head, "title"), image, items)
    }
}

/**
 * Google Drive, after you sign in with Google. ObsiLearn asks only to read your files (drive.readonly).
 * Files are "gdrive:<file id>"; the source's [Source.uri] is the folder id.
 */
object Drive {
    const val SCOPE = "https://www.googleapis.com/auth/drive.readonly"
    private const val API = "https://www.googleapis.com/drive/v3/files"
    private val json = Json { ignoreUnknownKeys = true }

    /** A fresh access token, without asking you again. Throws when you must sign in again. */
    fun token(context: Context): String {
        val req = com.google.android.gms.auth.api.identity.AuthorizationRequest.builder()
            .setRequestedScopes(listOf(com.google.android.gms.common.api.Scope(SCOPE)))
            .build()
        val r = com.google.android.gms.tasks.Tasks.await(
            com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(context).authorize(req),
            30, java.util.concurrent.TimeUnit.SECONDS,
        )
        if (r.hasResolution() || r.accessToken == null) throw SourceException("Sign in to Google again: Sources, then ⋮ on the Drive source, then Edit.")
        return r.accessToken!!
    }

    data class File(val id: String, val name: String, val folder: Boolean, val size: Long)

    /** The files and folders right inside one folder. "root" is My Drive. */
    fun children(http: OkHttpClient, token: String, folderId: String): List<File> {
        val out = ArrayList<File>()
        var page: String? = null
        do {
            val url = Uri.parse(API).buildUpon()
                .appendQueryParameter("q", "'$folderId' in parents and trashed = false")
                .appendQueryParameter("fields", "nextPageToken, files(id, name, mimeType, size)")
                .appendQueryParameter("pageSize", "1000")
                .appendQueryParameter("supportsAllDrives", "true")
                .appendQueryParameter("includeItemsFromAllDrives", "true")
                .apply { page?.let { appendQueryParameter("pageToken", it) } }
                .build().toString()
            val body = http.newCall(Request.Builder().url(url).header("Authorization", "Bearer $token").build()).execute().use { r ->
                if (r.code == 401) throw SourceException("Sign in to Google again: Sources, then ⋮ on the Drive source, then Edit.")
                if (!r.isSuccessful) throw SourceException(SourceErrors.http(r.code, "Google Drive"))
                r.body!!.string()
            }
            val o = json.parseToJsonElement(body).jsonObject
            o["files"]?.jsonArray.orEmpty().map { it.jsonObject }.forEach { f ->
                val mime = f["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                out += File(
                    f["id"]?.jsonPrimitive?.contentOrNull.orEmpty(), f["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    mime == "application/vnd.google-apps.folder", f["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L,
                )
            }
            page = o["nextPageToken"]?.jsonPrimitive?.contentOrNull
        } while (page != null)
        return out
    }

    fun list(context: Context, http: OkHttpClient, s: Source, onFile: () -> Unit = {}): List<Entry> {
        val token = token(context)
        val out = ArrayList<Entry>()
        fun walk(id: String, path: List<String>, depth: Int) {
            if (depth > 8) return
            for (f in children(http, token, id)) {
                if (f.name.startsWith(".")) continue
                if (f.folder) walk(f.id, path + f.name, depth + 1) else { out += Entry(path + f.name, "gdrive:" + f.id, f.size); onFile() }
            }
        }
        walk(s.uri, emptyList(), 0)
        return out
    }

    fun url(uri: String): String = "$API/${uri.removePrefix("gdrive:")}?alt=media&supportsAllDrives=true"
}
