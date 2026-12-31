package com.trektalk.shared.domain.trek

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Instant
import kotlinx.datetime.*
import kotlinx.datetime.format.char

/** The trek as a GPX 1.1 file. It has the route, times and heights, and nothing about people or the phone. */
fun gpx(trek: Trek, points: List<TrackPoint>, zone: TimeZone = TimeZone.currentSystemDefault()): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<gpx version=\"1.1\" creator=\"TrekTalk\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
    append("<trk><name>${gpxName(trek, zone).escapeXml()}</name><trkseg>\n")
    for (point in points) {
        append("<trkpt lat=\"${point.latitude.withDecimals(7)}\" lon=\"${point.longitude.withDecimals(7)}\">")
        point.altitude?.let { append("<ele>${it.withDecimals(1)}</ele>") }
        append("<time>${Instant.fromEpochSeconds(point.time.floorDiv(1000))}</time></trkpt>\n")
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

/** The "&" comes first, because the others put new ones into the text. */
private fun String.escapeXml(): String = replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("'", "&apos;")

/** Always with a dot and ordinary digits, whatever the language of the phone is. */
private fun Double.withDecimals(count: Int): String {
    if (!isFinite()) return "0." + "0".repeat(count)
    var scale = 1L
    repeat(count) { scale *= 10 }
    val number = (abs(this) * scale).roundToLong()
    val sign = if (this < 0 && number > 0) "-" else ""
    return sign + number / scale + "." + (number % scale).toString().padStart(count, '0')
}
