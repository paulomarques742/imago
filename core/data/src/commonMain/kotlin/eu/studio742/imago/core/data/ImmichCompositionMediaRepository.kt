package eu.studio742.imago.core.data

import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import eu.studio742.imago.core.immich.ImmichApi
import eu.studio742.imago.core.immich.generated.ImmichKeyPermissions
import eu.studio742.imago.core.immich.requirePermission
import eu.studio742.imago.core.model.AssetReference
import eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
import eu.studio742.imago.core.model.LibraryFilter

@Singleton
class ImmichCompositionMediaRepository @Inject constructor(
    private val configuration: ConfigurationRepository,
    private val api: ImmichApi,
    private val library: LibraryRepository,
    private val device: DevicePhotoSaver,
) : CompositionMediaRepository {
    override fun media(query: String?) = library.assets(LibraryFilter.ALL, query = query)
    override fun thumbnailUrl(assetId: String) = library.thumbnailUrl(assetId)
    override fun previewUrl(assetId: String) = library.previewUrl(assetId)
    override fun originalUrl(assetId: String) = library.originalUrl(assetId)
    override fun videoPlaybackUrl(assetId: String) = library.videoPlaybackUrl(assetId)
    override fun apiKey(assetId: String) = library.apiKey(assetId)
    override suspend fun downloadOriginal(assetId: String, destination: File) = library.downloadOriginal(assetId, destination)
    override suspend fun checkCanUpload(targetLibraryId: String) =
        api.requirePermission(configuration.source(targetLibraryId).connection(), ImmichKeyPermissions.UPLOAD_ASSET)
    override suspend fun uploadComposition(targetLibraryId: String, file: File, fileName: String, mimeType: String, createdAt: String) {
        api.uploadAsset(configuration.source(targetLibraryId).connection(), file, fileName, mimeType, createdAt)
    }

    override suspend fun saveSticker(png: File, fileName: String, sourceAssetId: String, createdAt: String): SavedMedia {
        val target = stickerLibrary(configuration.libraries.value, sourceAssetId, configuration.lastExportLibraryId)
            ?: return device.save(png, fileName, PNG, createdAt, sourceAssetId.takeIf(::isDevicePhoto))
        val uploaded = api.uploadAsset(configuration.source(target).connection(), png, fileName, PNG, createdAt)
        return SavedMedia(AssetReference(target, uploaded.assetId).encode(), sha1Base64(png), fileName, png.length())
    }

    private fun isDevicePhoto(assetId: String) =
        runCatching { AssetReference.parse(assetId).libraryId == DEVICE_LIBRARY_ID }.getOrDefault(false)

    private companion object {
        const val PNG = "image/png"
    }
}
