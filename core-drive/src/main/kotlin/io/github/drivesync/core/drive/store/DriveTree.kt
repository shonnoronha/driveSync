package io.github.drivesync.core.drive.store

import io.github.drivesync.core.drive.api.DriveChange
import io.github.drivesync.core.drive.api.DriveFile
import io.github.drivesync.core.sync.model.RelPath

/** Paths inside a pair folder, worked out from a flat list of Drive files (full listing or cache plus changes). */
internal object DriveTree {
    /**
     * Breadth-first from [rootId]: every live file reachable through live folders, with its path. Files that are
     * trashed, outside the pair, or under a folder that left it are not reachable, so they drop out.
     */
    fun paths(
        rootId: String,
        files: Collection<DriveFile>,
    ): List<Pair<DriveFile, RelPath>> {
        val children = HashMap<String, MutableList<DriveFile>>()
        files.filter { !it.trashed }.forEach { file ->
            file.parents.forEach { parent -> children.getOrPut(parent) { mutableListOf() } += file }
        }
        val out = mutableListOf<Pair<DriveFile, RelPath>>()
        val visited = mutableSetOf(rootId)
        var level: List<Pair<String, RelPath?>> = listOf(rootId to null)
        while (level.isNotEmpty()) {
            val found =
                level.flatMap { (folderId, folderPath) ->
                    children[folderId].orEmpty().map { it to childPath(folderPath, it.name) }
                }
            out += found
            level = found.filter { (file, _) -> file.isFolder && visited.add(file.id) }.map { (f, p) -> f.id to p }
        }
        return out
    }

    /**
     * Applies change-feed entries to [files] (by id). Gone, trashed or outside files are dropped or ignored. Returns
     * the folders that newly appeared inside the pair: the feed may not name what they hold.
     */
    fun apply(
        rootId: String,
        files: MutableMap<String, DriveFile>,
        changes: List<DriveChange>,
    ): List<String> {
        val appeared = mutableListOf<String>()
        for (change in changes) {
            val id = change.fileId ?: continue
            val file = change.file?.takeUnless { change.removed || it.trashed }
            when {
                file == null -> {
                    files.remove(id)
                }

                id in files || file.parents.any { it == rootId || it in files } -> {
                    if (file.isFolder && id !in files) appeared += id
                    files[id] = file
                }
            }
        }
        return appeared
    }

    private fun childPath(
        parent: RelPath?,
        name: String,
    ): RelPath {
        val segment = DriveNames.toSegment(name)
        return parent?.child(segment) ?: RelPath.of(segment)
    }
}
