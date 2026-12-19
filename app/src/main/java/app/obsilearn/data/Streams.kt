package app.obsilearn.data

import android.content.Context
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import app.obsi.core.player.StreamSource
import app.obsi.core.player.playerHttp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/**
 * One playable copy of a lesson, shared with the core player. [Streams.via] is "saved" for the copy on the phone,
 * else the source kind. [Streams.headers] go with every request, for a WebDAV login.
 */
typealias Streams = app.obsi.core.player.Streams

/** Finds where a lesson plays from, for the shared player: the copy on the phone first, then its source. */
class LessonStreams(
    private val context: Context,
    private val store: CourseStore,
    private val offline: () -> Offline,
) : StreamSource {
    /** The login for a share address, for the player's share reader. */
    fun sourceFor(uri: String): Source? = store.sourceFor(uri)

    /** Looked up off the main thread: a Google Drive lesson asks Google for a token first. */
    override fun candidates(id: String): Flow<Streams> = flow {
        offline().localStreams(id)?.let { emit(it) }
        // A lesson resumed at a cold start (the media button, a widget) waits for the courses to be read.
        store.awaitLoaded()
        val (course, _, lesson) = store.find(id) ?: return@flow
        if (lesson.media.isBlank()) return@flow
        val (url, headers) = store.playable(course.sourceId, lesson.media)
        val kind = store.source(course.sourceId)?.kind.orEmpty()
        emit(Streams(url, if (lesson.kind == "video") url else null, kind, headers = headers))
    }.flowOn(kotlinx.coroutines.Dispatchers.IO)

    /** Plays files on the phone (content:// and file://) and shares as well as from the network. */
    override fun dataSource(url: String?, s: Streams?): DataSource.Factory {
        val net = if (s == null) playerHttp() else playerHttp("ObsiLearn", s.headers)
        return RoutingDataSource.Factory(
            DefaultDataSource.Factory(context, net),
            Smb.Factory { u: String -> sourceFor(u) },
        )
    }

    override val noSourceText = "This lesson could not be found. Check that its source is there, then try again."

    override fun allFailedText(why: String) = "It would not play ($why). Check that its source is there, then try again."
}
