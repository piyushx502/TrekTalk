package com.trektalk.shared.domain.trek

import java.io.StringReader
import java.util.Locale
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.stream.StreamSource
import javax.xml.validation.SchemaFactory
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.xml.sax.InputSource

class GpxTest {
    private val language = Locale.getDefault()
    private val trek =
        Trek(1, startedAt = 1_800_000_000_000, endedAt = 1_800_000_900_000, mode = TrackingMode.Endurance)

    private fun point(second: Long, altitude: Double?) = TrackPoint(
        second, 1, 1_800_000_000_000 + second * 1000 + 123, 32.2401234, -77.1999999, 5f, altitude, 1.2f, 90f,
    )

    /** The official rules of GPX 1.1, from topografix.com. */
    private fun check(gpx: String) {
        val rules = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
            .newSchema(StreamSource(javaClass.getResourceAsStream("/gpx.xsd")))
        rules.newValidator().validate(StreamSource(StringReader(gpx)))
    }

    @After
    fun restoreLanguage() = Locale.setDefault(language)

    @Test
    fun `a trek follows the official rules, also with missing heights`() {
        val points = listOf(point(0, 2050.44), point(12, null), point(24, -3.0))
        val gpx = gpx(trek, points, TimeZone.of("Asia/Kolkata"))
        check(gpx)
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(gpx)))
        assertEquals("2027-01-15 13.30", document.getElementsByTagName("name").item(0).textContent)
        val first = document.getElementsByTagName("trkpt").item(0)
        assertEquals("32.2401234", first.attributes.getNamedItem("lat").nodeValue)
        assertEquals("-77.1999999", first.attributes.getNamedItem("lon").nodeValue)
        assertEquals(3, document.getElementsByTagName("trkpt").length)
        assertEquals(
            listOf("2050.4", "-3.0"),
            (0..1).map {
                document.getElementsByTagName("ele").item(it).textContent
            },
        )
        assertEquals("2027-01-15T08:00:12Z", document.getElementsByTagName("time").item(1).textContent)
        assertFalse("nothing about the phone", "accuracy" in gpx || "Endurance" in gpx)
    }

    @Test
    fun `an interrupted trek and other number styles are fine`() {
        // Arabic and German phones write numbers in other ways.
        for (tag in listOf("ar-EG", "de-DE", "hi-IN-u-nu-deva")) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            check(gpx(trek.copy(endedAt = 1_800_000_024_000), List(50) { point(it * 12L, 100.0) }))
        }
        check(gpx(trek, emptyList()))
        check(gpx(trek, listOf(point(0, Double.NaN), point(12, Double.POSITIVE_INFINITY))))
    }
}
