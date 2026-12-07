package io.github.drivesync.core.drive.api

import kotlinx.serialization.Serializable

/** A Drive v3 `File` resource, limited to the fields this app requests. Drive sends int64 values as strings. */
@Serializable
data class DriveFile(
    val id: String,
    val name: String = "",
    val mimeType: String = "",
    val size: String? = null,
    val md5Checksum: String? = null,
    val version: String? = null,
    val modifiedTime: String? = null,
    val createdTime: String? = null,
    val parents: List<String> = emptyList(),
    val trashed: Boolean = false,
    val appProperties: Map<String, String> = emptyMap(),
) {
    val isFolder: Boolean get() = mimeType == FOLDER_MIME_TYPE

    companion object {
        const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
    }
}

/** `about.get` with `fields=storageQuota` (FR-M5). Drive sends int64 values as strings; no limit means unlimited. */
@Serializable
data class DriveAbout(
    val storageQuota: StorageQuota = StorageQuota(),
) {
    @Serializable
    data class StorageQuota(
        val limit: String? = null,
        val usage: String? = null,
    )
}

/** `changes.getStartPageToken`: where the change feed starts from now. */
@Serializable
data class DriveStartPageToken(
    val startPageToken: String,
)

/** One entry of the change feed. [file] is the file as it is now; [removed] means gone for good (or not visible). */
@Serializable
data class DriveChange(
    val fileId: String? = null,
    val removed: Boolean = false,
    val file: DriveFile? = null,
)

@Serializable
data class DriveChangeList(
    val changes: List<DriveChange> = emptyList(),
    val nextPageToken: String? = null,
    /** Only on the last page: the token for the next call. */
    val newStartPageToken: String? = null,
)

/** One version Drive keeps of a file (Rewind). */
@Serializable
data class DriveRevision(
    val id: String,
    val modifiedTime: String? = null,
    val md5Checksum: String? = null,
    val size: String? = null,
    val keepForever: Boolean = false,
)

@Serializable
data class DriveRevisionList(
    val revisions: List<DriveRevision> = emptyList(),
    val nextPageToken: String? = null,
)

@Serializable
data class DriveFileList(
    val files: List<DriveFile> = emptyList(),
    val nextPageToken: String? = null,
)

/** Request body for create/update. Null fields are left out of the JSON, so they stay unchanged on update. */
@Serializable
data class DriveFileMetadata(
    val name: String? = null,
    val mimeType: String? = null,
    val parents: List<String>? = null,
    val modifiedTime: String? = null,
    val trashed: Boolean? = null,
    val appProperties: Map<String, String>? = null,
)

/** Drive's JSON error body: `{"error": {"code": 403, "message": "...", "errors": [{"reason": "..."}]}}`. */
@Serializable
internal data class DriveErrorBody(
    val error: Details? = null,
) {
    @Serializable
    data class Details(
        val code: Int = 0,
        val message: String = "",
        val errors: List<Reason> = emptyList(),
    )

    @Serializable
    data class Reason(
        val reason: String = "",
    )
}

/** Partial-response field lists (PRD 6.3: request only what is needed). */
object DriveFields {
    const val FILE = "id,name,mimeType,size,md5Checksum,version,modifiedTime,createdTime,parents,trashed,appProperties"
    const val LIST = "nextPageToken,files($FILE)"
}
