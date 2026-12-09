package eu.studio742.imago

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import eu.studio742.imago.core.data.CameraThumbnail
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer

/** The small JPEG a camera keeps for each file, read over the cable for the import grid. */
class CameraThumbnailFetcher(private val thumbnail: CameraThumbnail, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val bytes = thumbnail.read()?.takeIf { it.isNotEmpty() } ?: throw IOException("The camera has no preview for this file.")
        SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), options.fileSystem),
            mimeType = "image/jpeg",
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<CameraThumbnail> {
        override fun create(data: CameraThumbnail, options: Options, imageLoader: ImageLoader): Fetcher =
            CameraThumbnailFetcher(data, options)
    }
}
