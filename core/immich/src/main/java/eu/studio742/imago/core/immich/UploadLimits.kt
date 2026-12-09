package eu.studio742.imago.core.immich

import java.util.concurrent.ConcurrentHashMap
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/**
 * What each address is known to put in front of Immich that limits the size of a request.
 *
 * Cloudflare, Tunnel included, refuses a request body above 100 MB on its Free and Pro plans, and
 * Immich takes each file in a single request: a larger file never arrives through such an address.
 * The app learns it from the answers themselves — any of them, the address probe included — so
 * nothing has to be configured. It is held in memory: the first probe of each run learns it again.
 */
class UploadLimits {
    private val cloudflare = ConcurrentHashMap.newKeySet<String>()

    /** The largest file worth sending through [address], or null when nothing is known to limit it. */
    fun limitFor(address: String): Long? = originOf(address)?.takeIf { it in cloudflare }?.let { CLOUDFLARE_FILE_LIMIT }

    internal fun observe(url: HttpUrl, response: Response) {
        val viaCloudflare = response.header("cf-ray") != null ||
            response.header("server").orEmpty().equals("cloudflare", ignoreCase = true)
        if (viaCloudflare) cloudflare += originOf(url)
    }

    /** Reads every answer, on each hop, for the marks of what answered. */
    internal inner class Observer : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response =
            chain.proceed(chain.request()).also { observe(chain.request().url, it) }
    }

    companion object {
        /**
         * Below Cloudflare's 100 MB with room for the multipart around the file. Counted in decimal
         * megabytes, the smaller reading of "100 MB".
         */
        const val CLOUDFLARE_FILE_LIMIT = 95L * 1000 * 1000

        private fun originOf(url: HttpUrl) = "${url.scheme}://${url.host.lowercase()}:${url.port}"
        private fun originOf(address: String) = address.trim().toHttpUrlOrNull()?.let(::originOf)
    }
}
