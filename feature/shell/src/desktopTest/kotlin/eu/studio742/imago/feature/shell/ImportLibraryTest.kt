package eu.studio742.imago.feature.shell

import eu.studio742.imago.core.model.DEVICE_LIBRARY_ID
import eu.studio742.imago.core.model.LibrarySource
import eu.studio742.imago.core.model.UNIFIED_LIBRARY_ID
import org.junit.Assert.assertEquals
import org.junit.Test

/** A camera plugged in imports into the library in use; the unified one is two places, so the device's photos. */
class ImportLibraryTest {
    @Test fun aCameraImportsIntoTheLibraryInUse() {
        assertEquals("server-1", importLibraryFor("server-1", emptyList()))
        assertEquals(DEVICE_LIBRARY_ID, importLibraryFor(DEVICE_LIBRARY_ID, emptyList()))
    }

    @Test fun fromTheUnifiedLibraryItImportsIntoTheDevice() {
        assertEquals(DEVICE_LIBRARY_ID, importLibraryFor(UNIFIED_LIBRARY_ID, emptyList()))
    }

    @Test fun withoutImportsIntoTheDeviceItGoesToAServerLibrary() {
        val libraries = listOf(device, server("server-1"), server("server-2"))
        assertEquals("server-2", importLibraryFor("server-2", libraries, deviceAllowed = false))
        assertEquals("server-1", importLibraryFor(UNIFIED_LIBRARY_ID, libraries, deviceAllowed = false))
        assertEquals("server-1", importLibraryFor(DEVICE_LIBRARY_ID, libraries, deviceAllowed = false))
        assertEquals(null, importLibraryFor(DEVICE_LIBRARY_ID, listOf(device), deviceAllowed = false))
    }

    private val device = LibrarySource(DEVICE_LIBRARY_ID, "Device")
    private fun server(id: String) = LibrarySource(id, id, serverUrls = listOf("https://$id.invalid"), apiKey = "key")
}
