package com.trektalk.app.tracking

import com.trektalk.app.data.TrackPoint
import com.trektalk.app.data.Trek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The trek as a GPX 1.1 file. It has the route, times and heights, and nothing about people or the phone. */
fun gpx(trek: Trek, points: List<TrackPoint>, zone: ZoneId = ZoneId.systemDefault()): String = buildString {
    append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
    append("<gpx version=\"1.1\" creator=\"TrekTalk\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
    append("<trk><name>").append(gpxName(trek, zone)).append("</name><trkseg>\n")
    for (point in points) {
        append(String.format(Locale.US, "<trkpt lat=\"%.7f\" lon=\"%.7f\">", point.latitude, point.longitude))
        point.altitude?.let { append(String.format(Locale.US, "<ele>%.1f</ele>", it)) }
        append("<time>").append(Instant.ofEpochMilli(point.time).truncatedTo(ChronoUnit.SECONDS)).append("</time>")
        append("</trkpt>\n")
    }
    append("</trkseg></trk>\n</gpx>\n")
}

fun gpxName(trek: Trek, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm", Locale.US).withZone(zone).format(Instant.ofEpochMilli(trek.startedAt))
