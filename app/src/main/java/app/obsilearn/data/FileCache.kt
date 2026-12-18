package app.obsilearn.data

import java.io.File

/** The folder of fetched lesson files: kept under a size, the files used longest ago going first. */
object FileCache {
    /** About 400 MB of lesson files. Saved-for-offline files are kept elsewhere and never counted. */
    const val MAX_BYTES = 400L * 1024 * 1024

    /** Deletes the oldest files in [dir] (not in its folders) until it fits in [max]. [keep] always stays. */
    fun trim(dir: File, max: Long = MAX_BYTES, keep: File? = null) {
        val files = dir.listFiles().orEmpty().filter { it.isFile }
        var total = files.sumOf { it.length() }
        if (total <= max) return
        for (f in files.sortedBy { it.lastModified() }) {
            if (total <= max) break
            if (keep != null && f.absolutePath == keep.absolutePath) continue
            val n = f.length()
            if (f.delete()) total -= n
        }
    }

    /** Deletes the folders in [dir] used longest ago until they fit in [max]: one folder per PDF's pictures. */
    fun trimFolders(dir: File, max: Long = 200L * 1024 * 1024) {
        val folders = dir.listFiles().orEmpty().filter { it.isDirectory }.map { it to it.walkBottomUp().filter { f -> f.isFile }.sumOf { f -> f.length() } }
        var total = folders.sumOf { it.second }
        if (total <= max) return
        for ((f, n) in folders.sortedBy { it.first.lastModified() }) {
            if (total <= max) break
            if (f.deleteRecursively()) total -= n
        }
    }

    /** Moves [from] to [to]. A rename can fail (a file in the way, another disk): then it is copied. */
    fun move(from: File, to: File) {
        if (from.renameTo(to)) return
        to.delete()
        if (from.renameTo(to)) return
        from.copyTo(to, overwrite = true)
        from.delete()
    }
}
