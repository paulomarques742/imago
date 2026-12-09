package eu.studio742.imago.core.immich

import eu.studio742.imago.core.model.ImmichPerson
import eu.studio742.imago.core.model.MapMarker
import eu.studio742.imago.core.model.UserMessage
import eu.studio742.imago.core.model.UserMessageException
import eu.studio742.imago.core.model.AssetPage
import eu.studio742.imago.core.model.ImmichConnection
import eu.studio742.imago.core.model.LibraryFilter
import eu.studio742.imago.core.model.ImmichAlbum
import eu.studio742.imago.core.model.AlbumAddition
import eu.studio742.imago.core.model.ImmichAsset
import eu.studio742.imago.core.model.ImmichAssetDetail
import eu.studio742.imago.core.model.ImmichEdit
import eu.studio742.imago.core.model.ImmichTimeBucket
import eu.studio742.imago.core.model.ServerVersion
import eu.studio742.imago.core.model.AssetType
import eu.studio742.imago.core.immich.generated.ImmichContract
import eu.studio742.imago.core.immich.generated.ImmichKeyPermissions
import java.io.File

interface ImmichApi {
    suspend fun currentUserId(connection: ImmichConnection): String = error("User identity unavailable")
    suspend fun validateConnection(connection: ImmichConnection): ServerVersion

    /**
     * The permissions the key was created with, as Immich names them; [ImmichKeyPermissions.ALL]
     * stands for every one. A tap waits for it, so it gives up quickly on a slow server. A fake that
     * does not care about permissions grants them all.
     */
    suspend fun keyPermissions(connection: ImmichConnection): Set<String> = setOf(ImmichKeyPermissions.ALL)

    /**
     * Whether an Immich server is answering at this address, without a key and with a short timeout.
     *
     * It is used to choose between a library's several addresses — the home network one and the
     * external one. Never throws: an address that does not answer in time is just an unavailable
     * address.
     */
    suspend fun ping(serverUrl: String, timeoutMillis: Long = 1_500): Boolean

    suspend fun searchAssets(
        connection: ImmichConnection,
        page: Int,
        pageSize: Int,
        filter: LibraryFilter,
        month: String? = null,
        albumId: String? = null,
        query: String? = null,
        /** Only the photos where every one of these people is. */
        personIds: List<String> = emptyList(),
    ): AssetPage

    /**
     * Every stack of this account, with the photos each holds. One request for all of them: the
     * contract has no paging here, and a library's stacks are few next to its photos.
     */
    suspend fun stacks(connection: ImmichConnection): List<eu.studio742.imago.core.model.ImmichStack> =
        error("Stacks are not available here")

    /** One stack, with the photos it holds now. */
    suspend fun stack(connection: ImmichConnection, stackId: String): eu.studio742.imago.core.model.ImmichStack =
        error("Stacks are not available here")

    /**
     * Stacks [assetIds], the first as the cover. Each goes in through the cover of the stack it is
     * already in, so that stack comes along whole instead of losing the photo to the new one.
     */
    suspend fun createStack(connection: ImmichConnection, assetIds: List<String>): eu.studio742.imago.core.model.ImmichStack =
        error("Stacks are not available here")

    /** Makes [assetId], already in the stack, its cover. */
    suspend fun setStackCover(connection: ImmichConnection, stackId: String, assetId: String): Unit =
        error("Stacks are not available here")

    /** Takes [assetId] out of the stack; Immich refuses it for the cover. */
    suspend fun removeFromStack(connection: ImmichConnection, stackId: String, assetId: String): Unit =
        error("Stacks are not available here")

    /** Undoes the stack; its photos stay, each on its own. */
    suspend fun deleteStack(connection: ImmichConnection, stackId: String): Unit =
        error("Stacks are not available here")

    /** The people the server recognises, the named ones first, without the ones hidden in Immich. */
    suspend fun people(connection: ImmichConnection): List<ImmichPerson> = error("People are not available here")

    /** The server's "on this day" memories for [day]: one per earlier year, the most recent first. */
    suspend fun onThisDay(connection: ImmichConnection, day: java.time.LocalDate): List<ServerDayMemory> =
        error("Memories are not available here")

    /** Every photo of this account the server knows the place of. */
    suspend fun mapMarkers(connection: ImmichConnection): List<MapMarker> = error("The map is not available here")

    /** The face the server shows for [personId]. */
    fun personThumbnailUrl(connection: ImmichConnection, personId: String): String = error("People are not available here")

    /** Search dedicated to the composer; it does not change the main library, which stays photographic. */
    suspend fun searchMedia(
        connection: ImmichConnection,
        page: Int,
        pageSize: Int,
        types: Set<AssetType> = setOf(AssetType.IMAGE, AssetType.VIDEO),
        query: String? = null,
    ): AssetPage

    suspend fun getAlbums(connection: ImmichConnection): List<ImmichAlbum>

    /** A new album of this account, with [assetIds] already in it. */
    suspend fun createAlbum(connection: ImmichConnection, name: String, assetIds: List<String>): ImmichAlbum =
        error("Albums cannot be created here")

    /** A photo already in the album counts in [AlbumAddition.alreadyThere], not as a failure. */
    suspend fun addToAlbum(connection: ImmichConnection, albumId: String, assetIds: List<String>): AlbumAddition =
        error("Albums cannot be changed here")

    /** Takes them out of the album only; they stay in the library. Returns how many came out. */
    suspend fun removeFromAlbum(connection: ImmichConnection, albumId: String, assetIds: List<String>): Int =
        error("Albums cannot be changed here")

    suspend fun renameAlbum(connection: ImmichConnection, albumId: String, name: String): Unit =
        error("Albums cannot be changed here")

    /** The album goes; its photos stay in the library. */
    suspend fun deleteAlbum(connection: ImmichConnection, albumId: String): Unit =
        error("Albums cannot be deleted here")

    /**
     * Photos and videos by what is in them ("beach", "birthday cake"), the closest first. The
     * filters are the grid's: an album, favourites only, a date range. [language] is the query's.
     */
    suspend fun smartSearch(
        connection: ImmichConnection,
        page: Int,
        pageSize: Int,
        query: String,
        albumId: String? = null,
        favoritesOnly: Boolean = false,
        takenAfter: String? = null,
        takenBefore: String? = null,
        language: String? = null,
        /** Only the photos where every one of these people is. */
        personIds: List<String> = emptyList(),
    ): AssetPage = error("This server cannot search by content here")

    /** Whether the server has searching by content on; false when it cannot be asked. */
    suspend fun smartSearchAvailable(connection: ImmichConnection): Boolean = false

    /** What is in the trash, photos and videos, the most recently trashed first. */
    suspend fun trashedAssets(connection: ImmichConnection, page: Int, pageSize: Int): AssetPage =
        error("This server has no trash here")

    /** How many days the server keeps the trash before deleting it; null when it does not say. */
    suspend fun trashDays(connection: ImmichConnection): Int? = null

    suspend fun restoreFromTrash(connection: ImmichConnection, assetIds: List<String>): Unit =
        error("This server has no trash here")

    /** Everything in the trash, deleted for good. */
    suspend fun emptyTrash(connection: ImmichConnection): Unit = error("This server has no trash here")
    suspend fun getTimeBuckets(connection: ImmichConnection): List<ImmichTimeBucket>

    /**
     * All the photos of a month, in a single request.
     *
     * The response comes in columns — one vector of ids, another of dates, another of favourites —
     * which is why it fits in about a tenth of what the paginated search costs for the same
     * content. In exchange it has no file name or checksum: it is for knowing *which* photos exist
     * and where they are in the timeline, not for describing them in full.
     */
    suspend fun getTimeBucketAssets(connection: ImmichConnection, timeBucket: String): List<ImmichAsset>

    /** The photo with EXIF, which the paginated search does not bring. */
    suspend fun getAssetDetail(connection: ImmichConnection, assetId: String): ImmichAssetDetail

    suspend fun setFavorite(connection: ImmichConnection, assetId: String, isFavorite: Boolean)

    /** Into the archive or back to the timeline, all in one request. */
    suspend fun setArchived(connection: ImmichConnection, assetIds: List<String>, archived: Boolean): Unit =
        error("The archive is not available here")

    /** The archived photos and videos, page by page, the newest first. */
    suspend fun archivedAssets(connection: ImmichConnection, page: Int, pageSize: Int): AssetPage =
        error("The archive is not available here")

    /** Several in a single request — a selection of two hundred is not two hundred requests. */
    suspend fun setFavorites(connection: ImmichConnection, assetIds: List<String>, isFavorite: Boolean) {
        assetIds.forEach { setFavorite(connection, it, isFavorite) }
    }

    /** Moves to Immich's trash; `force` deletes for good. */
    suspend fun deleteAsset(connection: ImmichConnection, assetId: String, force: Boolean = false)

    suspend fun deleteAssets(connection: ImmichConnection, assetIds: List<String>, force: Boolean = false) {
        assetIds.forEach { deleteAsset(connection, it, force) }
    }

    fun thumbnailUrl(connection: ImmichConnection, assetId: String): String
    fun previewUrl(connection: ImmichConnection, assetId: String): String
    fun originalUrl(connection: ImmichConnection, assetId: String): String
    fun videoPlaybackUrl(connection: ImmichConnection, assetId: String): String

    suspend fun downloadOriginal(connection: ImmichConnection, assetId: String, destination: File)

    /** The first [bytes] of the original, or all of it if it is shorter. */
    suspend fun readOriginalHead(connection: ImmichConnection, assetId: String, bytes: Int): ByteArray =
        error("Reading part of an original is unavailable")

    /** The server's own edits of the photo — crop, rotation, mirror — in the order it applies them. */
    suspend fun getAssetEdits(connection: ImmichConnection, assetId: String): List<ImmichEdit> =
        error("Immich edits unavailable")

    /** Replaces all of the photo's edits; an empty list removes them. */
    suspend fun replaceAssetEdits(connection: ImmichConnection, assetId: String, edits: List<ImmichEdit>): Unit =
        error("Immich edits unavailable")

    suspend fun exportEditedAsset(
        connection: ImmichConnection,
        originalAssetId: String,
        jpeg: File,
        fileName: String,
        fileCreatedAt: String,
    ): ImmichExportResult

    /**
     * Standalone upload of a file — a composition, an exported copy, a photo received from another
     * app. It never creates a stack with an original. [ImmichUploadResult.status] is `duplicate`
     * when the server already had a file with the same content.
     */
    suspend fun uploadAsset(
        connection: ImmichConnection,
        file: File,
        fileName: String,
        mimeType: String,
        fileCreatedAt: String,
    ): ImmichUploadResult

    /**
     * Asks the server, by SHA-1, which of [files] it already has. One answer per file, matched by
     * [ImmichChecksumQuery.id]. Asks for the same permission as an upload.
     */
    suspend fun checkBulkUpload(connection: ImmichConnection, files: List<ImmichChecksumQuery>): List<ImmichUploadCheck> =
        error("Upload checks are not available here")

    /**
     * Uploads an original from a camera, a card or a disk, read as it goes. Unlike [uploadAsset] it
     * keeps the dates the file has at its source and sends the checksum, so the server answers a
     * file it already has as a duplicate before reading the bytes.
     */
    suspend fun uploadOriginal(connection: ImmichConnection, original: ImmichOriginalUpload): ImmichUploadResult =
        error("Uploading originals is not available here")
}

/**
 * Fails now with [ImmichApiException.MissingPermission] if the key lacks [permission].
 *
 * It is for what costs work before the request — a confirmation, rendering an export: whoever
 * left the permission out hears it on the tap, not at the end. When the key's permissions cannot be
 * read it lets through, and the request itself answers.
 */
suspend fun ImmichApi.requirePermission(connection: ImmichConnection, permission: String) {
    val granted = try {
        keyPermissions(connection)
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (_: Exception) {
        return
    }
    if (!ImmichKeyPermissions.grants(granted, permission)) throw ImmichApiException.MissingPermission(listOf(permission))
}

/**
 * The header the API key goes in, for whoever requests images from the server outside this client
 * — the Android image loader, the desktop thumbnail cache. It comes from the generated contract.
 */
const val IMMICH_API_KEY_HEADER: String = ImmichContract.API_KEY_HEADER

data class ImmichUploadResult(val assetId: String, val status: String) {
    val isDuplicate: Boolean get() = status == DUPLICATE

    companion object {
        const val DUPLICATE = "duplicate"
    }
}

/** One file to ask about: [id] is the caller's own, echoed in the answer. */
data class ImmichChecksumQuery(val id: String, val sha1Hex: String)

/** Why the server would refuse a file, as the contract names it; [OTHER] for a reason it adds later. */
enum class ImmichUploadRejection { DUPLICATE, UNSUPPORTED_FORMAT, OTHER }

data class ImmichUploadCheck(
    val id: String,
    /** The server does not have the file and would take it. */
    val accepted: Boolean,
    val rejection: ImmichUploadRejection? = null,
    /** The asset with the same content, when the server already has it. */
    val existingAssetId: String? = null,
    /** That asset is in the server's trash. */
    val isTrashed: Boolean = false,
)

/**
 * An original to upload. [open] is called once per attempt and gives [length] bytes whose SHA-1 is
 * [sha1Hex]; the caller closes nothing, the upload does.
 */
class ImmichOriginalUpload(
    val fileName: String,
    val mimeType: String,
    val length: Long,
    val sha1Hex: String,
    /** When the photo was taken, ISO-8601. */
    val fileCreatedAt: String,
    /** When the file last changed at its source, ISO-8601. */
    val fileModifiedAt: String,
    val open: () -> java.io.InputStream,
)

data class ImmichExportResult(
    val assetId: String,
    val status: String,
    val stackedWithOriginal: Boolean,
    val stackingFailed: Boolean,
    /** Why the stack was not made, when the upload went through and it was not. A closed set: no text from the server. */
    val stackingFailure: StackingFailure? = null,
)

/** What kept an uploaded export from being stacked with its original. */
enum class StackingFailure {
    /** The key lacks `stack.create`, or the server no longer accepts it. */
    PERMISSION,

    /** The server answered 4xx: typically the two photos are not the same account's. */
    REJECTED,

    /** The server answered 5xx. */
    SERVER,

    /** Nothing answered, or a proxy answered in its place. */
    UNREACHABLE,
    OTHER,
}

object ImmichCompatibility {
    val minimum = ServerVersion(2, 6, 0)
    val latestContractValidated = ServerVersion(3, 1, 0)
}

/**
 * The Immich client's failures, each with the sentence for the person ([UserMessage]). The
 * technical detail — the body of an error response, for example — goes in [detail], for the logs.
 */
sealed class ImmichApiException(
    message: UserMessage,
    args: List<Any> = emptyList(),
    cause: Throwable? = null,
    val detail: String = "",
) : UserMessageException(message, args, cause) {
    class InvalidUrl : ImmichApiException(UserMessage.IMMICH_INVALID_URL)
    class Authentication : ImmichApiException(UserMessage.IMMICH_KEY_REJECTED)

    /** The key is valid but was created without [permissions]. */
    class MissingPermission(val permissions: List<String>, detail: String = "") : ImmichApiException(
        UserMessage.IMMICH_PERMISSION_MISSING,
        listOf(permissions.joinToString(", ")),
        detail = detail,
    )
    class UnsupportedVersion(val actual: ServerVersion) : ImmichApiException(
        UserMessage.IMMICH_VERSION_UNSUPPORTED,
        listOf(actual.toString(), ImmichCompatibility.minimum.toString()),
    )
    class Server(val status: Int, detail: String) : ImmichApiException(
        UserMessage.IMMICH_SERVER_ERROR,
        listOf(status),
        detail = detail,
    )
    open class Connection(cause: Throwable, message: UserMessage = UserMessage.IMMICH_UNREACHABLE) : ImmichApiException(message, cause = cause)

    /** A proxy or access service answered in place of Immich: a login page, a redirect to another host, a 407. */
    class Protected : ImmichApiException(UserMessage.IMMICH_PROTECTED)
    class CertificateRequired(cause: Throwable) : Connection(cause, UserMessage.IMMICH_CERTIFICATE_REQUIRED)
    class CertificateUntrusted(cause: Throwable) : Connection(cause, UserMessage.IMMICH_CERTIFICATE_UNTRUSTED)
}

/** A memory as the server sends it: the year it remembers and its photos, whole. */
data class ServerDayMemory(val year: Int, val assets: List<eu.studio742.imago.core.model.ImmichAsset>)
