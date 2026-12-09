package eu.studio742.imago.core.data

import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
import eu.studio742.imago.core.model.UserMessage
import eu.studio742.imago.core.model.UserMessageException
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Saves into the folders chosen as the library: the folder of the photo it was made from, when that photo is
 * in one of them, otherwise the first folder chosen. Never over an existing file.
 */
class FolderPhotoSaver(private val folders: FolderLibraryRepository) : DevicePhotoSaver {
    override suspend fun save(file: File, fileName: String, mimeType: String, createdAt: String, nearAssetId: String?): SavedMedia =
        withContext(Dispatchers.IO) {
            val folder = targetFolder(folders.folders.value.map(Path::of), nearAssetId)
                ?: throw UserMessageException(UserMessage.FOLDERS_NONE)
            val target = FolderLibraryRepository.freeName(folder, fileName)
            Files.copy(file.toPath(), target, StandardCopyOption.COPY_ATTRIBUTES)
            runCatching { folders.syncCatalog() }
            val id = target.toUri().toString()
            val stamp = "local:${Files.size(target)}:${Files.getLastModifiedTime(target).toMillis() / 1000}"
            SavedMedia(AssetReference(DEVICE_LIBRARY_ID, id).encode(), stamp, target.fileName.toString(), Files.size(target))
        }

    companion object {
        /** The folder for a file made from [nearAssetId]: its own when it sits in one of [roots], else the first root. */
        fun targetFolder(roots: List<Path>, nearAssetId: String?): Path? {
            val near = nearAssetId
                ?.let { runCatching { FolderLibraryRepository.fileOf(AssetReference.parse(it).localId).parent }.getOrNull() }
                ?.takeIf { parent -> Files.isDirectory(parent) && roots.any { parent.startsWith(it) } }
            return near ?: roots.firstOrNull { Files.isDirectory(it) }
        }
    }
}
