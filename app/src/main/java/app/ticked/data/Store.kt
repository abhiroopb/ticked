package app.ticked.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** What [Store.load] found: the data, and whether an unreadable file had to be set aside to get it. */
data class Loaded(val data: AppData, val setAside: File? = null)

/**
 * Keeps the app's state in one JSON file in the app's private folder. Saves write a temp file, flush it to disk and move
 * it into place, so a crash or power loss mid-save leaves the previous copy whole. A file that cannot be read is set
 * aside, never overwritten. Use one Store per file per process: [save] is synchronised on the instance.
 */
class Store(private val file: File) {

    fun load(): Loaded {
        if (!file.exists()) return Loaded(AppData())
        return try {
            Loaded(Codec.decode(file.readText()))
        } catch (e: Exception) {
            val aside = File(file.parentFile, "${file.name}.unreadable-${System.currentTimeMillis()}")
            val moved = try {
                file.copyTo(aside, overwrite = true); aside
            } catch (_: Exception) {
                null
            }
            Loaded(AppData(), moved ?: file)
        }
    }

    @Synchronized
    fun save(data: AppData) = write(file, Codec.encode(data))

    /** Keeps a copy of the current file before a restore replaces everything. */
    @Synchronized
    fun keepBeforeRestore() {
        if (file.exists()) write(File(file.parentFile, "${file.name}.before-restore"), file.readText())
    }

    private fun write(target: File, text: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(text.toByteArray())
            out.fd.sync()
        }
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: Exception) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
