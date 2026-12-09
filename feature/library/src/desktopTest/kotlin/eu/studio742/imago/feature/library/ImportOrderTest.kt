package eu.studio742.imago.feature.library

import eu.studio742.imago.core.data.ImportSourceFile
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** The import grid in the order chosen: oldest or newest first, the days and the files within them. */
class ImportOrderTest {
    private fun file(name: String, at: String) = ImportFileUi(
        ImportSourceFile(name, name, "image/jpeg", 1, at, at),
        LocalDate.parse(at.take(10)),
        onServer = false,
        selected = true,
    )

    private val files = listOf(
        file("b.jpg", "2026-11-30T12:00:00Z"),
        file("c.jpg", "2026-12-01T09:00:00Z"),
        file("a.jpg", "2026-11-30T08:00:00Z"),
    )

    @Test fun oldestFirst() {
        val days = importDays(files, newestFirst = false)
        assertEquals(listOf(LocalDate.parse("2026-11-30"), LocalDate.parse("2026-12-01")), days.keys.toList())
        assertEquals(listOf("a.jpg", "b.jpg"), days.values.first().map { it.file.fileName })
    }

    @Test fun newestFirst() {
        val days = importDays(files, newestFirst = true)
        assertEquals(listOf(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-11-30")), days.keys.toList())
        assertEquals(listOf("b.jpg", "a.jpg"), days.values.last().map { it.file.fileName })
    }
}
