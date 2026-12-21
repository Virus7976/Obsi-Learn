package app.obsilearn.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import app.obsi.core.lock.PrivateMarks
import app.obsi.core.lock.PrivateRules
import app.obsilearn.ObsiLearnApp
import app.obsilearn.data.SavedVideo

/*
 * Settings › Private in ObsiLearn: a course (or a podcast) can be private. It leaves the courses page, Home,
 * the Files tab and search, and so do its lessons' highlights and places.
 */

/** The ids of every lesson in a private course, and of the files (PDFs, pages) those lessons have. */
fun privateLessonIds(app: ObsiLearnApp, hidden: Set<String> = PrivateMarks.hidden.value): Set<String> {
    val ids = PrivateRules.ids(hidden, "course")
    if (ids.isEmpty()) return emptySet()
    val out = HashSet<String>()
    app.courses.state.value.courses.filter { it.id in ids }.forEach { c ->
        c.lessons.forEach { l ->
            out += l.id
            c.filesOf(l.id).forEach { (uri, _, _) -> out += app.fileId(l.id, uri) }
        }
    }
    return out
}

/** [list] without the lessons of private courses. For code that is not a screen. */
fun List<SavedVideo>.withoutPrivateLessons(app: ObsiLearnApp): List<SavedVideo> {
    val gone = privateLessonIds(app)
    return if (gone.isEmpty()) this else filter { it.meta.id !in gone }
}

/**
 * [this] without the lessons of private courses, again whenever a mark or a course changes. While Settings ›
 * Private is open they stay, like any other lesson (see [PrivateMarks.inLists]).
 */
@Composable
fun List<SavedVideo>.shownLessons(): List<SavedVideo> {
    val app = LocalApp.current
    val hidden by PrivateMarks.inLists.collectAsState()
    val data by app.courses.state.collectAsState()
    val list = this
    return remember(list, hidden, data) {
        val gone = privateLessonIds(app, hidden)
        if (gone.isEmpty()) list else list.filter { it.meta.id !in gone }
    }
}
