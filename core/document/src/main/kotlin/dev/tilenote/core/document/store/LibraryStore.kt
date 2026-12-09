package dev.tilenote.core.document.store

import dev.tilenote.core.document.codec.LibraryCodec
import dev.tilenote.core.document.model.Library
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * File-backed library with a crash-safe write: encode to a temp file, fsync, keep the
 * previous file as a backup, then atomically rename. No database, no cloud.
 */
class LibraryStore(private val dir: File) {
    private val file = File(dir, "library.json")
    private val backup = File(dir, "library.json.bak")

    val path: String get() = file.absolutePath

    @Synchronized
    fun load(): Library? = read(file) ?: read(backup)

    @Synchronized
    fun save(library: Library) {
        dir.mkdirs()
        val tmp = File.createTempFile("library-", ".tmp", dir)
        try {
            FileOutputStream(tmp).use { out ->
                out.write(LibraryCodec.encode(library).toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
            if (file.exists()) {
                file.copyTo(backup, overwrite = true)
            }
            try {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun read(source: File): Library? =
        runCatching {
            if (source.exists()) LibraryCodec.decode(source.readText()) else null
        }.getOrNull()
}
