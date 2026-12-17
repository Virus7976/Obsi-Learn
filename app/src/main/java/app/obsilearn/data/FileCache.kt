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

    /** Moves [from] to [to]. A rename can fail (a file in the way, another disk): then it is copied. */
    fun move(from: File, to: File) {
        if (from.renameTo(to)) return
        to.delete()
        if (from.renameTo(to)) return
        from.copyTo(to, overwrite = true)
        from.delete()
    }
}
