package app.obsilearn.data

/**
 * Video and audio files shared in from another app (a file app, a chat, a download manager). One file becomes a
 * lesson in Links. Several at once become a course of their own: these rules pick which files play, their order
 * and the course's name.
 */
object SharedCourse {
    /** True for a file that plays: a video or audio type, or a name that ends like one. */
    fun playable(name: String, mime: String?): Boolean {
        val m = mime.orEmpty().lowercase()
        if (m.startsWith("video/") || m.startsWith("audio/")) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in Layout.videoExt || ext in Layout.audioExt
    }

    /** The files in the order a person counts their names: "2 Intro" before "10 Wrap up". */
    fun <T> ordered(items: List<T>, name: (T) -> String): List<T> = items.sortedWith(compareBy(Layout.natural, name))

    /**
     * A name for the course from what its files' names share, like "Photography Basics" for
     * "Photography Basics - 01 Light.mp4" and "Photography Basics - 02 Shade.mp4". [fallback] when they share
     * nothing worth a name, or there is only one.
     */
    fun name(names: List<String>, fallback: String): String {
        val stems = names.map { it.substringBeforeLast('.').replace('_', ' ').trim() }.filter { it.isNotBlank() }
        if (stems.size < 2) return fallback
        var prefix = stems.first()
        for (s in stems.drop(1)) {
            var i = 0
            while (i < prefix.length && i < s.length && prefix[i].equals(s[i], ignoreCase = true)) i++
            prefix = prefix.take(i)
            if (prefix.isEmpty()) break
        }
        // The shared part often stops inside a lesson number ("Course - 0") or on the mark before it.
        val cut = prefix.trimEnd { it.isDigit() || it.isWhitespace() || it in "-–—_.,:;|#([" }
        var title = Layout.title(cut).trim()
        // "Spanish A1 Lesson 03": the course is "Spanish A1", not "Spanish A1 Lesson".
        val words = title.split(' ')
        if (words.size > 1 && words.last().lowercase() in GENERIC) title = words.dropLast(1).joinToString(" ").trimEnd { !it.isLetterOrDigit() }
        // Names a phone or a chat app gives ("WhatsApp Video 2024-12-01 at 10.00") say when, not what.
        val byDevice = title.substringBefore(' ').lowercase() in DEVICE
        return if (title.length >= 3 && title.any { it.isLetter() } && title.lowercase() !in GENERIC && !byDevice) title else fallback
    }

    /** The first word of names that phones, cameras and chat apps give files. */
    private val DEVICE = setOf("whatsapp", "signal", "telegram", "vid", "img", "pxl", "dsc", "dji", "gopr", "screen", "screenrecorder", "recording", "ptt", "aud")

    /** Words file names share that say nothing about the course: "Lesson 1", "Lesson 2" is not a course called Lesson. */
    private val GENERIC = setOf(
        "lesson", "lecture", "video", "vid", "part", "episode", "ep", "chapter", "module", "clip", "track",
        "audio", "recording", "record", "voice", "screen recording", "untitled", "new recording", "img", "mov",
        "pxl", "dsc", "dji", "gopr", "whatsapp video", "whatsapp audio", "ptt", "aud", "screen", "screenrecorder",
    )
}
