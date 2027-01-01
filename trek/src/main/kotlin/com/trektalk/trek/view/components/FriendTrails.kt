package com.trektalk.trek.view.components

import androidx.compose.ui.graphics.Color
import com.trektalk.design.components.MapLine
import com.trektalk.design.components.MapPoint
import com.trektalk.design.theme.MapColors
import com.trektalk.shared.domain.message.Content
import com.trektalk.shared.domain.squad.Member

/** By sender ID. The colour is the place in the squad, so it stays as long as nobody joins or leaves. */
internal fun friendColors(squads: List<List<Member>>): Map<Long, Color> =
    squads.flatMap { members -> members.map { it.senderId }.sorted().withIndex() }
        .associate { (index, id) -> id to MapColors.Friends[index % MapColors.Friends.size] }

/** The [parts] of a trail, and dots across what is missing between them. */
internal fun trailLines(parts: List<List<Content.Location>>, color: Color): List<MapLine> {
    val walked = parts.map { part -> part.map { MapPoint(it.latitude, it.longitude) } }
    return walked.map { MapLine(it, color) } +
        walked.zipWithNext { before, after -> MapLine(listOf(before.last(), after.first()), color, isDotted = true) }
}
