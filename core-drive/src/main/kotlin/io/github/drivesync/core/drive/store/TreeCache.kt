package io.github.drivesync.core.drive.store

import io.github.drivesync.core.drive.api.DriveFile
import io.github.drivesync.core.sync.store.AccessMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What one pair's Drive folder looked like at the last scan, and where the change feed continues from. Only a
 * shortcut: a missing or broken cache just means a full listing.
 */
@Serializable
data class CachedTree(
    val pairFolderId: String,
    val accessMode: AccessMode,
    /** Change feed token to continue from. */
    val token: String,
    /** When the folder was last listed in full; a full listing runs at least once a day anyway. */
    val fullScanAt: Long,
    /** Every live file and folder under the pair folder. */
    val files: List<DriveFile>,
)

interface TreeCache {
    suspend fun load(
        pairFolderId: String,
        mode: AccessMode,
    ): CachedTree?

    suspend fun save(tree: CachedTree)

    /** Sign-out: the cache holds file names, so it goes with the rest of the app's data. */
    suspend fun clearAll()
}

/** One JSON file per pair and access mode, written atomically (temp file, then rename). */
class FileTreeCache(
    private val dir: File,
) : TreeCache {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun load(
        pairFolderId: String,
        mode: AccessMode,
    ): CachedTree? =
        withContext(Dispatchers.IO) {
            val file = fileFor(pairFolderId, mode)
            if (!file.exists()) return@withContext null
            runCatching { json.decodeFromString<CachedTree>(file.readText()) }
                .getOrNull()
                ?.takeIf { it.pairFolderId == pairFolderId && it.accessMode == mode }
        }

    override suspend fun save(tree: CachedTree) =
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val target = fileFor(tree.pairFolderId, tree.accessMode)
            val temp = File(dir, target.name + ".tmp")
            temp.writeText(json.encodeToString(tree))
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
            Unit
        }

    override suspend fun clearAll() =
        withContext(Dispatchers.IO) {
            dir.deleteRecursively()
            Unit
        }

    private fun fileFor(
        pairFolderId: String,
        mode: AccessMode,
    ) = File(dir, "${pairFolderId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }}-${mode.name}.json")
}
