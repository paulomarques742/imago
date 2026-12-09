package eu.studio742.imago.core.immich

import eu.studio742.imago.core.model.ImmichConnection
import eu.studio742.imago.core.model.diagnostics.DiagnosticOperation
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ImportUploadApiTest {
    private lateinit var server: MockWebServer
    private val api = OkHttpImmichApi(OkHttpClient())

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After fun tearDown() = server.shutdown()

    @Test fun anOriginalGoesWithItsChecksumAndTheDatesItHasAtTheSource() = runTest {
        server.enqueue(MockResponse().setBody("""{"major":3,"minor":1,"patch":0}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"asset-1","status":"created"}"""))
        val bytes = "raw bytes".toByteArray()
        var opened = 0

        val result = api.uploadOriginal(
            connection(),
            ImmichOriginalUpload(
                fileName = "DSC01234.ARW",
                mimeType = "image/x-sony-arw",
                length = bytes.size.toLong(),
                sha1Hex = "0123abcd",
                fileCreatedAt = "2026-11-30T09:15:00+01:00",
                fileModifiedAt = "2026-11-30T09:15:02+01:00",
                open = { opened++; bytes.inputStream() },
            ),
        )

        server.takeRequest()
        server.takeRequest()
        val upload = server.takeRequest()
        val multipart = upload.body.readUtf8()
        assertEquals("/api/assets", upload.path)
        assertEquals("0123abcd", upload.getHeader("x-immich-checksum"))
        assertTrue(multipart.contains("2026-11-30T09:15:00+01:00"))
        assertTrue(multipart.contains("2026-11-30T09:15:02+01:00"))
        assertTrue(multipart.contains("filename=\"DSC01234.ARW\""))
        assertTrue(multipart.contains("raw bytes"))
        // Immich 3 dropped the device fields; sending them would be refused.
        assertFalse(multipart.contains("deviceAssetId"))
        assertEquals(1, opened)
        assertEquals(ImmichUploadResult("asset-1", "created"), result)
    }

    @Test fun onImmich2TheDeviceAssetIdIsTheSameForTheSameContent() = runTest {
        server.enqueue(MockResponse().setBody("""{"major":2,"minor":6,"patch":3}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"asset-1","status":"duplicate"}"""))

        val result = api.uploadOriginal(connection(), original("cafe01"))

        server.takeRequest()
        server.takeRequest()
        assertTrue(server.takeRequest().body.readUtf8().contains("imago-import-cafe01"))
        assertTrue(result.isDuplicate)
    }

    @Test fun theBulkCheckSaysWhatTheServerHasAndWhy() = runTest {
        server.enqueue(MockResponse().setBody("""{"major":3,"minor":1,"patch":0}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(
            MockResponse().setBody(
                """{"results":[
                  {"id":"0","action":"accept"},
                  {"id":"1","action":"reject","reason":"duplicate","assetId":"a-1","isTrashed":false},
                  {"id":"2","action":"reject","reason":"duplicate","assetId":"a-2","isTrashed":true},
                  {"id":"3","action":"reject","reason":"unsupported-format"},
                  {"id":"4","action":"reject","reason":"something-new"}
                ]}""",
            ),
        )

        val answers = api.checkBulkUpload(connection(), (0..4).map { ImmichChecksumQuery("$it", "sha-$it") })

        server.takeRequest()
        server.takeRequest()
        val request = server.takeRequest()
        assertEquals("/api/assets/bulk-upload-check", request.path)
        assertTrue(request.body.readUtf8().startsWith("""{"assets":[{"id":"0","checksum":"sha-0"}"""))
        assertEquals(
            listOf(
                ImmichUploadCheck("0", accepted = true),
                ImmichUploadCheck("1", false, ImmichUploadRejection.DUPLICATE, "a-1", isTrashed = false),
                ImmichUploadCheck("2", false, ImmichUploadRejection.DUPLICATE, "a-2", isTrashed = true),
                ImmichUploadCheck("3", false, ImmichUploadRejection.UNSUPPORTED_FORMAT),
                ImmichUploadCheck("4", false, ImmichUploadRejection.OTHER),
            ),
            answers,
        )
    }

    @Test fun aTooLargeUploadIsAServerErrorWithItsStatus() = runTest {
        server.enqueue(MockResponse().setBody("""{"major":3,"minor":1,"patch":0}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.enqueue(MockResponse().setResponseCode(413).setBody("<html>Request Entity Too Large</html>"))

        val error = runCatching { api.uploadOriginal(connection(), original("beef")) }.exceptionOrNull()

        assertEquals(413, (error as ImmichApiException.Server).status)
    }

    /** The check is told apart in the diagnostics, and never taken for an asset id. */
    @Test fun theBulkCheckHasItsOwnDiagnosticOperation() {
        assertEquals(DiagnosticOperation.IMPORT_CHECK, OkHttpImmichApi.diagnosticOperationForPath("/api/assets/bulk-upload-check"))
        assertEquals(DiagnosticOperation.UPLOAD, OkHttpImmichApi.diagnosticOperationForPath("/api/assets"))
    }

    private fun original(sha1: String) = ImmichOriginalUpload(
        fileName = "a.jpg",
        mimeType = "image/jpeg",
        length = 3,
        sha1Hex = sha1,
        fileCreatedAt = "2026-01-01T00:00:00Z",
        fileModifiedAt = "2026-01-01T00:00:00Z",
        open = { "abc".byteInputStream() },
    )

    private fun connection() = ImmichConnection(serverUrl = server.url("/").toString(), apiKey = "secret")
}
