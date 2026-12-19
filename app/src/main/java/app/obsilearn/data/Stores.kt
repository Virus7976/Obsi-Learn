package app.obsilearn.data

import app.obsi.core.*
import app.obsi.core.data.*
import app.obsi.core.obsidian.*
import app.obsi.core.ui.*
import app.obsi.core.update.*
import app.obsi.core.link.*
import app.obsi.core.share.*

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

class Library(private val context: Context) :
    JsonFileStore<List<SavedVideo>>(File(context.filesDir, "library.json")) {
    /**
     * Empty at first, then filled once the file is read off the main thread, so a big library never holds
     * up the app's start. Every change waits for the read, so an empty list can never be written over it.
     * The playing place of each lesson is in its own small file (see PlaceStore). The player saves the place
     * every 45 seconds; that used to rewrite the whole library and its backup copy each time.
     */
    private val places = PlaceStore(File(context.filesDir, "positions.json"))
    private val _state = MutableStateFlow<List<SavedVideo>>(emptyList())
    val videos: StateFlow<List<SavedVideo>> = _state.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    /** True once the library file has been read. A link to a lesson waits for it. */
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()
    private val loadLatch = java.util.concurrent.CountDownLatch(1)

    /** Held for every change, so sync's merge and a highlight made at the same moment never undo each other. */
    private val lock = Any()

    init {
        // The last place reaches its file when the app leaves the screen.
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
                override fun onStop(owner: androidx.lifecycle.LifecycleOwner) { places.flushNow() }
            })
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                readOrNull()?.let { file ->
                    val saved = runCatching { places.all() }.getOrDefault(emptyMap())
                    val inFile = file.associateBy { it.meta.id }
                    places.prune { id, p -> inFile[id]?.let { p.at > it.playedAt } ?: false }
                    _state.value = PlaceStore.mergeInto(file, saved, { it.meta.id }, { it.playedAt }) { v, p -> v.copy(positionSec = p.sec, playedAt = p.at) }
                }
            } finally {
                _loaded.value = true
                loadLatch.countDown()
            }
        }
    }

    /** Waits until the file has been read. Blocks: every change calls it before it changes anything. */
    private fun waitRead() { loadLatch.await() }

    /** Waits until the file has been read, without blocking a thread. */
    suspend fun awaitLoaded() { _loaded.first { it } }

    /** The whole list, once the file has been read. Waits for it: call off the main thread only. */
    fun loadedVideos(): List<SavedVideo> { waitRead(); return _state.value }

    /**
     * The lesson's playing place. Kept in memory and in the small place file; the library file takes it with
     * its next real change. Never waits for the read or the lock, so the player never stalls: a place set
     * while a change is being written can be missed in memory only, and the place file still has it.
     */
    fun setPlace(id: String, sec: Double, at: Long = System.currentTimeMillis()) {
        places.put(id, sec, at)
        _state.update { list -> list.map { if (it.meta.id == id) it.copy(positionSec = sec, playedAt = at) else it } }
    }

    override fun encode(value: List<SavedVideo>) = storeJson.encodeToString(ListSerializer(SavedVideo.serializer()), value)
    override fun decode(text: String) = storeJson.decodeFromString(ListSerializer(SavedVideo.serializer()), text)

    fun get(id: String): SavedVideo? = _state.value.firstOrNull { it.meta.id == id }

    /** One change to the list, written once, under the lock. */
    private inline fun change(block: (List<SavedVideo>) -> List<SavedVideo>) {
        waitRead()
        synchronized(lock) {
            _state.value = block(_state.value)
            persist(_state.value)
        }
    }

    /**
     * Puts in another device's list. Each lesson is joined with the copy here ([mergeIncoming]), so a
     * highlight made here while sync was reading the vault is kept, not overwritten.
     */
    fun replaceAll(list: List<SavedVideo>) = syncEdit { list }

    /** Sync's change, made on the list as it is at this moment, each lesson joined with the copy here. */
    fun syncEdit(step: (List<SavedVideo>) -> List<SavedVideo>) = change { now -> mergeIncoming(now, step(now)) }

    fun upsert(video: SavedVideo) = change { list ->
        val now = System.currentTimeMillis()
        val old = list.firstOrNull { it.meta.id == video.meta.id }
        val without = list.filterNot { it.meta.id == video.meta.id }
        listOf(withGoneMarks(old, video, now).copy(updatedAt = now)) + without
    }

    /**
     * Brings the library in line with the courses: a new lesson gets a place, a renamed one its new title.
     * Highlights, progress and notes stay. A lesson that left its course stays too, so nothing you made is lost.
     */
    fun sync(metas: List<VideoMeta>) {
        waitRead()
        synchronized(lock) {
            val list = _state.value
            val byId = list.associateBy { it.meta.id }
            var changed = false
            val now = System.currentTimeMillis()
            val next = ArrayList<SavedVideo>(maxOf(byId.size, metas.size))
            val seen = HashSet<String>()
            for (m in metas) {
                seen += m.id
                val old = byId[m.id]
                if (old == null) { changed = true; next += SavedVideo(meta = m, addedAt = now) }
                else {
                    val meta = m.copy(durationSec = maxOf(m.durationSec, old.meta.durationSec), published = m.published.ifBlank { old.meta.published })
                    if (meta != old.meta) changed = true
                    next += old.copy(meta = meta)
                }
            }
            list.forEach { if (it.meta.id !in seen) next += it }
            if (!changed) return
            _state.value = next
            persist(next)
        }
    }

    /** Change one video in place without moving it to the top. */
    fun edit(id: String, block: (SavedVideo) -> SavedVideo) = change { list ->
        val now = System.currentTimeMillis()
        list.map { if (it.meta.id == id) stamped(it, block(it), now) else it }
    }

    /** Change many videos in place, with one write. */
    fun editAll(ids: Set<String>, block: (SavedVideo) -> SavedVideo) {
        if (ids.isEmpty()) return
        change { list ->
            val now = System.currentTimeMillis()
            list.map { if (it.meta.id in ids) stamped(it, block(it), now) else it }
        }
    }

    /** Many videos, each changed its own way, with one write. Ids not in [changes] stay as they are. */
    fun editEach(changes: Map<String, (SavedVideo) -> SavedVideo>) {
        if (changes.isEmpty()) return
        change { list ->
            val now = System.currentTimeMillis()
            list.map { v -> changes[v.meta.id]?.let { stamped(v, it(v), now) } ?: v }
        }
    }

    /**
     * Done or not done changed and the edit gave no time: it changed now. The newer change wins between phones.
     * A highlight that went gets a removal mark, so it does not come back from another phone.
     */
    private fun stamped(old: SavedVideo, new: SavedVideo, now: Long): SavedVideo {
        // The place was set by an edit (start over): an older one in the place file must not come back.
        if (old.positionSec != new.positionSec) places.drop(new.meta.id)
        val marked = withGoneMarks(old, new, now)
        return if (old.done != marked.done && old.doneChangedAt == marked.doneChangedAt) marked.copy(doneChangedAt = now) else marked
    }

    /** True when a transcript is kept for [id]. Only looks at the file, so it costs nothing on the main thread. */
    fun hasTranscript(id: String): Boolean = transcriptStamp(id) > 0L

    fun remove(id: String) = removeAll(setOf(id))

    /** Many at once, with one write. */
    fun removeAll(ids: Set<String>) {
        if (ids.isEmpty()) return
        change { list -> list.filterNot { it.meta.id in ids } }
        ids.forEach { File(transcriptDir(), "$it.json").delete() }
    }

    private fun transcriptDir() = File(context.filesDir, "transcripts").also { it.mkdirs() }

    /** When a transcript was last written, or 0 when there is none. */
    fun transcriptStamp(id: String): Long = File(transcriptDir(), "$id.json").lastModified()

    fun saveTranscript(id: String, data: TranscriptData) {
        runCatching {
            // Written whole or not at all: a phone that dies mid-write never leaves half a transcript.
            StoreFiles.writeAtomic(File(transcriptDir(), "$id.json"), storeJson.encodeToString(TranscriptData.serializer(), data))
        }
    }

    fun loadTranscript(id: String): TranscriptData? = runCatching {
        storeJson.decodeFromString(TranscriptData.serializer(), File(transcriptDir(), "$id.json").readText())
    }.getOrNull()
}
