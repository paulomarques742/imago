package eu.studio742.imago.core.immich

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class UploadLimitsTest {
    private lateinit var server: MockWebServer
    private val limits = UploadLimits()
    private lateinit var api: OkHttpImmichApi

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        api = OkHttpImmichApi(OkHttpClient.Builder().withConnectionProfiles(ConnectionProfileRegistry(), uploadLimits = limits).build())
    }

    @After fun tearDown() = server.shutdown()

    /** The probe is where an address is first seen; it drops the app's interceptors but not this one. */
    @Test fun theAddressProbeLearnsThatCloudflareAnswers() = runTest {
        server.enqueue(MockResponse().setBody("""{"res":"pong"}""").setHeader("cf-ray", "8f00000000000000-LIS").setHeader("server", "cloudflare"))

        api.ping(address())

        assertEquals(UploadLimits.CLOUDFLARE_FILE_LIMIT, limits.limitFor(address()))
        assertEquals(UploadLimits.CLOUDFLARE_FILE_LIMIT, limits.limitFor(address().trimEnd('/') + "/api"))
    }

    @Test fun anAddressWithoutCloudflareHasNoKnownLimit() = runTest {
        server.enqueue(MockResponse().setBody("""{"res":"pong"}""").setHeader("server", "nginx"))

        api.ping(address())

        assertNull(limits.limitFor(address()))
        assertNull(limits.limitFor("not an address"))
    }

    private fun address() = server.url("/").toString()
}
