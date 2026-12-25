package id.voca.audio.core.audio

import java.io.File

/** Menjaga sumber audio dan cache turunannya selama pekerjaan masih memakainya. */
object AudioLeases {
    private val active = mutableMapOf<File, Int>()

    fun acquire(file: File): AutoCloseable {
        val key = file.absoluteFile.normalize()
        synchronized(active) { active[key] = active.getOrDefault(key, 0) + 1 }
        var released = false
        return AutoCloseable {
            synchronized(active) {
                if (!released) {
                    released = true
                    val remaining = active.getValue(key) - 1
                    if (remaining == 0) active.remove(key) else active[key] = remaining
                }
            }
        }
    }

    fun inUse(file: File): Boolean = synchronized(active) { isProtected(file.absoluteFile.normalize()) }

    fun deleteIfIdle(file: File): Boolean = synchronized(active) {
        !isProtected(file.absoluteFile.normalize()) && (!file.exists() || file.delete())
    }

    private fun isProtected(file: File): Boolean = active.keys.any { source ->
        if (source == file) return@any true
        val parent = file.parentFile
        if (source.parentFile == parent && file.name.startsWith("${source.name}.") && file.name.endsWith(".tmp")) {
            return@any true
        }
        if (source.parentFile?.name == "recordings") {
            val pcm = "${source.name}.fxpc"
            return@any when (parent?.name) {
                "pcm" -> file.name == pcm || file.name.startsWith("$pcm.")
                "nr" -> file.name.startsWith("nr-$pcm-") || file.name.startsWith("nr-${source.name}-")
                else -> false
            }
        }
        source.parentFile?.name == "pcm" && parent?.name == "nr" && file.name.startsWith("nr-${source.name}-")
    }
}
