package io.github.drivesync.core.drive.store

import io.github.drivesync.core.drive.api.DriveClient
import io.github.drivesync.core.drive.api.DriveFile
import io.github.drivesync.core.drive.api.DriveQuery
import io.github.drivesync.core.sync.model.RelPath
import io.github.drivesync.core.sync.model.RemoteEntry
import io.github.drivesync.core.sync.model.RemoteVersion
import io.github.drivesync.core.sync.model.Snapshot
import io.github.drivesync.core.sync.store.AccessMode
import io.github.drivesync.core.sync.store.RemoteStore
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * [RemoteStore] for one pair, rooted at the pair's Drive folder id (PRD 3.8). Paths are rebuilt from parent ids on
 * every call instead of being cached, so the re-checks before writes (PRD 3.9 rule 4) see Drive as it is now.
 * Where Drive holds several folders with one name, the one with the lowest id is used to place new items.
 * The queries are the same in both access modes: with full Drive access they simply also return files that other
 * apps or the Drive website put in the pair folder.
 */
@Suppress("TooManyFunctions") // One per RemoteStore operation, plus the path helpers they share.
class DriveRemoteStore(
    private val client: DriveClient,
    private val pairFolderId: String,
    override val accessMode: AccessMode = AccessMode.APP_FOLDER,
    /** With a cache, scans after the first read only Drive's change feed (PRD R8). Null lists in full every time. */
    private val cache: TreeCache? = null,
    private val now: () -> Long = System::currentTimeMillis,
) : RemoteStore {
    override suspend fun scan(): Snapshot<RemoteEntry> {
        val pairFolder = client.getOrNull(pairFolderId)
        when {
            pairFolder == null -> return Snapshot.Unavailable("The pair's Drive folder no longer exists")
            pairFolder.trashed -> return Snapshot.Unavailable("The pair's Drive folder is in the trash")
            !pairFolder.isFolder -> return Snapshot.Unavailable("The pair's Drive item is not a folder")
        }
        val tree = cache?.let { incremental(it) } ?: fullListing()
        return Snapshot.Available(tree.map { (file, path) -> file.toEntry(path) })
    }

    /** Breadth-first, one query per batch of folders of the same depth. Saves the result when there is a cache. */
    private suspend fun fullListing(): List<Pair<DriveFile, RelPath>> {
        // The token is taken first, so changes made while listing are replayed next time (upserts are harmless).
        val token = cache?.let { client.startPageToken() }
        val files = LinkedHashMap<String, DriveFile>()
        listSubtree(pairFolderId, files)
        val tree = DriveTree.paths(pairFolderId, files.values)
        if (cache != null && token != null) {
            cache.save(CachedTree(pairFolderId, accessMode, token, now(), tree.map { it.first }))
        }
        return tree
    }

    /** Lists every live file under [folderId] into [into]. */
    private suspend fun listSubtree(
        folderId: String,
        into: MutableMap<String, DriveFile>,
    ) {
        val visited = mutableSetOf(folderId)
        var level = listOf(folderId)
        while (level.isNotEmpty()) {
            val found = level.chunked(PARENTS_PER_QUERY).flatMap { client.listAll(DriveQuery.childrenOf(it)) }
            found.forEach { into[it.id] = it }
            level = found.filter { it.isFolder && visited.add(it.id) }.map { it.id }
        }
    }

    /**
     * The cached tree plus Drive's changes since the last scan, or null when a full listing is needed: no cache, a
     * day since the last full listing, or a token Drive no longer accepts. Stale data cannot lose files: every write
     * re-checks the live Drive file first (PRD 3.9 rule 4), and the daily full listing catches anything missed.
     */
    private suspend fun incremental(cache: TreeCache): List<Pair<DriveFile, RelPath>>? {
        val cached = cache.load(pairFolderId, accessMode) ?: return null
        if (now() - cached.fullScanAt > FULL_LISTING_EVERY_MS) return null
        val (changes, next) = client.changesSince(cached.token) ?: return null
        val files = LinkedHashMap(cached.files.associateBy { it.id })
        val appeared = DriveTree.apply(pairFolderId, files, changes)
        // A folder that appeared (moved in, restored from the trash) may hold files the feed never mentioned.
        appeared.filter { it in files }.forEach { listSubtree(it, files) }
        val tree = DriveTree.paths(pairFolderId, files.values)
        cache.save(cached.copy(token = next, files = tree.map { it.first }))
        return tree
    }

    override suspend fun stat(fileId: String): RemoteEntry? {
        val file = client.getOrNull(fileId)?.takeUnless { it.trashed } ?: return null
        val path = pathOf(file) ?: return null
        return file.toEntry(path)
    }

    override suspend fun lookup(path: RelPath): List<RemoteEntry> {
        val parents = foldersAt(path.parent).takeIf { it.isNotEmpty() } ?: return emptyList()
        return childrenNamed(parents.map { it.id }, path.name).map { it.toEntry(path) }
    }

    override suspend fun createFolder(path: RelPath): RemoteEntry {
        val parentId = folderIdFor(path.parent)
        return client.createFolder(path.name, parentId).toEntry(path)
    }

    override suspend fun upload(
        path: RelPath,
        replacesFileId: String?,
        modifiedTime: Long,
        content: InputStream,
        verifyBeforeCommit: suspend () -> Boolean,
    ): RemoteEntry? {
        val uploaded =
            if (replacesFileId != null) {
                client.uploadReplace(replacesFileId, modifiedTime, content, verifyBeforeCommit)
            } else {
                client.uploadNew(folderIdFor(path.parent), path.name, modifiedTime, content, verifyBeforeCommit)
            }
        return uploaded?.toEntry(path)
    }

    override suspend fun download(
        fileId: String,
        sink: OutputStream,
    ) = client.download(fileId, sink)

    override suspend fun move(
        fileId: String,
        to: RelPath,
    ): RemoteEntry {
        val current = client.getOrNull(fileId) ?: throw IOException("Drive file $fileId no longer exists")
        return client.move(fileId, to.name, folderIdFor(to.parent), current.parents).toEntry(to)
    }

    override suspend fun trash(fileId: String) {
        client.trash(fileId)
    }

    override suspend fun versions(fileId: String): List<RemoteVersion> =
        client.revisions(fileId).map {
            RemoteVersion(
                revisionId = it.id,
                md5 = it.md5Checksum,
                size = it.size?.toLongOrNull() ?: 0,
                modifiedTime = DriveClient.epochMillis(it.modifiedTime),
            )
        }

    override suspend fun downloadVersion(
        fileId: String,
        revisionId: String,
        sink: OutputStream,
    ) = client.downloadRevision(fileId, revisionId, sink)

    /** The path of [file] inside this pair, or null when it is not (or no longer) inside the pair folder. */
    private suspend fun pathOf(file: DriveFile): RelPath? {
        val segments = mutableListOf(DriveNames.toSegment(file.name))
        var parentId = file.parents.firstOrNull()
        repeat(MAX_DEPTH) {
            when (parentId) {
                null -> return null
                pairFolderId -> return RelPath.of(segments.asReversed().joinToString("/"))
            }
            val parent = client.getOrNull(parentId)?.takeUnless { it.trashed } ?: return null
            segments += DriveNames.toSegment(parent.name)
            parentId = parent.parents.firstOrNull()
        }
        return null
    }

    /** All live folders at [path] (the pair folder itself for null), following every same-name duplicate. */
    private suspend fun foldersAt(path: RelPath?): List<DriveFile> {
        var folders = listOf(client.getOrNull(pairFolderId) ?: return emptyList())
        for (segment in path?.segments.orEmpty()) {
            folders = childrenNamed(folders.map { it.id }, segment).filter { it.isFolder }
            if (folders.isEmpty()) return emptyList()
        }
        return folders
    }

    private suspend fun folderIdFor(path: RelPath?): String =
        if (path == null) {
            pairFolderId
        } else {
            foldersAt(path).minByOrNull { it.id }?.id ?: throw IOException("Drive folder $path does not exist")
        }

    private suspend fun childrenNamed(
        parentIds: List<String>,
        segment: String,
    ): List<DriveFile> {
        val exact = client.listAll(DriveQuery.childNamed(parentIds, segment))
        if (!DriveNames.mayBeMapped(segment)) return exact
        val mapped =
            client
                .listAll(
                    DriveQuery.childrenOf(parentIds),
                ).filter { DriveNames.toSegment(it.name) == segment }
        return (exact + mapped).distinctBy { it.id }
    }

    private companion object {
        /** Keeps `q` well under Drive's query length limit. */
        const val PARENTS_PER_QUERY = 40
        const val MAX_DEPTH = 256
        const val FULL_LISTING_EVERY_MS = 24L * 60 * 60 * 1000
    }
}

internal fun DriveFile.toEntry(path: RelPath): RemoteEntry =
    RemoteEntry(
        path = path,
        fileId = id,
        isFolder = isFolder,
        size = size?.toLongOrNull() ?: 0,
        md5 = md5Checksum,
        version = version?.toLongOrNull() ?: 0,
        modifiedTime = DriveClient.epochMillis(modifiedTime),
        mimeType = mimeType,
    )
