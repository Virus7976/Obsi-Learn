package app.obsilearn.data

/** The text search lives in the core now; ObsiLearn looks in its lessons. */
typealias TextIndex = app.obsi.core.data.TextIndex

fun app.obsi.core.data.TextIndex.searchLessons(
    query: String, items: List<SavedVideo>, perItem: Int = 3, limit: Int = 60, alive: () -> Boolean = { true },
): List<app.obsi.core.data.TextIndex.Found> =
    search(query, items.map { app.obsi.core.data.TextIndex.Item(it.meta.id, it.meta.isFile) }, perItem, limit, alive)
