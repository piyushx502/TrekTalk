package com.trektalk.shared.domain.trek

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format.char
import kotlinx.datetime.toLocalDateTime

/** The trek as a GPX 1.1 file. It has the route, times and heights, and nothing about people or the phone. */
fun gpx(trek: Trek, points: List<TrackPoint>, zone: TimeZone = TimeZone.currentSystemDefault()): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<gpx version=\"1.1\" creator=\"TrekTalk\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
    append("<trk><name>").append(gpxName(trek, zone).escapeXml()).append("</name><trkseg>\n")
    for (point in points) {
        append("<trkpt lat=\"").append(point.latitude.withDecimals(7))
        append("\" lon=\"").append(point.longitude.withDecimals(7)).append("\">")
        point.altitude?.let { append("<ele>").append(it.withDecimals(1)).append("</ele>") }
        append("<time>").append(Instant.fromEpochSeconds(point.time.floorDiv(1000))).append("</time>")
        append("</trkpt>\n")
    }
    append("</trkseg></trk>\n</gpx>\n")
}

fun gpxName(trek: Trek, zone: TimeZone = TimeZone.currentSystemDefault()): String =
    NAME.format(Instant.fromEpochMilliseconds(trek.startedAt).toLocalDateTime(zone))

private val NAME = LocalDateTime.Format {
    year()
    char('-')
    monthNumber()
    char('-')
    day()
    char(' ')
    hour()
    char('.')
    minute()
}

/** Escapes XML special characters defensively. */
private fun String.escapeXml(): String = buildString(length) {
    for (c in this@escapeXml) {
        when (c) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&apos;")
            else -> append(c)
        }
    }
}

/** Always with a dot and ordinary digits, whatever the language of the phone is. */
private fun Double.withDecimals(count: Int): String {
    if (!isFinite()) return "0" + if (count > 0) "." + "0".repeat(count) else ""
    var scale = 1L
    repeat(count) { scale *= 10 }
    val number = (abs(this) * scale).roundToLong()
    val sign = if (this < 0 && number > 0) "-" else ""
    return sign + number / scale + "." + (number % scale).toString().padStart(count, '0')
}
