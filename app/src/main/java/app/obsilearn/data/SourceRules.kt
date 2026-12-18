package app.obsilearn.data

/** Small rules about sources, kept apart from the screens so they can be tested. */
object SourceRules {
    /** How old a read may be before the app reads the source again by itself when it opens. */
    const val STALE_MS = 6 * 60 * 60 * 1000L

    /** An address in one form, so the same place typed twice is seen as the same: no trailing slash, no case in http addresses. */
    fun key(s: Source): String {
        val u = s.uri.trim().trimEnd('/')
        return when {
            u.startsWith("content:", true) || u.startsWith("file:", true) -> u
            s.kind == "gdrive" -> u
            else -> u.replace(Regex("^https?://", RegexOption.IGNORE_CASE), "").lowercase()
        }
    }

    /** The source already added for the same place as [s], or null. Video links are never the same. */
    fun duplicateOf(sources: List<Source>, s: Source): Source? {
        if (s.kind == "links") return null
        val k = key(s)
        return sources.firstOrNull { it.id != s.id && it.kind == s.kind && key(it) == k }
    }

    /**
     * New in a show: not played, and out since you followed it (a day of slack for feeds that are late).
     * The back catalogue of a show you just followed is not new.
     */
    fun isNewEpisode(published: Long, followedAt: Long, unplayed: Boolean): Boolean =
        unplayed && (followedAt <= 0L || published <= 0L || published >= followedAt - 24 * 60 * 60 * 1000L)

    /** Whether the phone can reach [s] now. Null [net] means nothing is known, so yes. */
    fun reachable(s: Source, net: SourceErrors.Net?): Boolean {
        if (net == null) return true
        if (s.kind == "folder" || s.kind == "links") return true
        if (!net.online) return false
        return !SourceErrors.isLan(s) || net.local
    }

    /** The sources to read again quietly when the app opens: read more than [STALE_MS] ago, and reachable now. */
    fun stale(sources: List<Source>, lastRead: (Source) -> Long, now: Long, net: SourceErrors.Net?): List<Source> =
        sources.filter { s -> s.kind != "links" && now - lastRead(s) > STALE_MS && reachable(s, net) }
}
