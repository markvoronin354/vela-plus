package app.vela.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportKindTest {
    @Test fun onlyOfferedKindsShowInMenuOrder() =
        assertEquals(listOf(ReportKind.CRASH, ReportKind.OBJECT), ReportKind.shown(listOf("INCIDENT_OBJECT_ON_ROAD", "INCIDENT_CRASH", "INCIDENT_NEW")))

    @Test fun usualKindsShowBeforeMapsAnswers() = assertEquals(6, ReportKind.shown(emptyList()).size)

    @Test fun anUnknownAnswerIsNeverSuccess() {
        assertEquals(ReportResult.NO_ANSWER, ReportResult.of(null))
        assertEquals(ReportResult.NO_ANSWER, ReportResult.of("something new"))
        assertEquals(ReportResult.ACCEPTED, ReportResult.of("accepted"))
        assertEquals(ReportResult.REHEARSED, ReportResult.of("rehearsed"))
    }

    @Test fun typesAreDistinct() {
        assertEquals(ReportKind.entries.size, ReportKind.entries.map { it.type }.toSet().size)
        assertTrue(ReportKind.entries.all { it.type.startsWith("INCIDENT_") })
        assertFalse(ReportResult.entries.filter { it != ReportResult.NO_ANSWER }.any { it.status == null })
    }
}
