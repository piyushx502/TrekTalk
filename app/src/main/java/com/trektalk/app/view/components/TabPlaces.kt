package com.trektalk.app.view.components

/** The part around Talk, on each side of its middle, that belongs to no tab. */
internal const val HALF_TALK = 36f

/** Free at both ends of the bar. */
private const val BAR_END = 5f

/** The container without a name, as it glides. */
internal const val CONTAINER = 56f
internal const val TAB_ICON = 26f

/** Between an icon and its name. */
internal const val NAME_GAP = 4f

/**
 * Where everything along the bar is. Lengths are in units of the drawing, and 0 is the middle of Talk. Two tabs stand
 * before Talk and two behind it. In [nameRooms] is how much each name needs, with the gap before it, or 0 if there is
 * no room for names.
 */
internal class TabPlaces(
    val length: Float, private val nameRooms: List<Float>, nameEnd: Float, leastTab: Float = LEAST_TAB,
) {
    private val side = sideRoom(length).coerceAtLeast(0f)

    /** The container of the open tab. */
    private val open = if (nameRooms.maxOrNull() == 0f || nameRooms.isEmpty()) {
        CONTAINER.coerceAtMost(side)
    } else {
        (TAB_ICON + nameRooms.max() + 2 * nameEnd).coerceAtMost((side - leastTab).coerceAtLeast(0f))
    }

    /** How much the container stretches to show a name. */
    val stretch = open - CONTAINER

    fun size(tab: Int, openTab: Int): Float = when {
        tab == openTab -> open
        tab / 2 == openTab / 2 -> side - open
        else -> side / 2
    }

    fun start(tab: Int, openTab: Int): Float {
        val pair = if (tab < 2) BAR_END - length / 2 else HALF_TALK
        return if (tab % 2 == 0) pair else pair + size(tab - 1, openTab)
    }

    /** The middle of the container before it stretches. */
    fun container(openTab: Int): Float = start(openTab, openTab) + CONTAINER / 2

    /** The middle of an icon. The open one stands with its name in the middle of the container. */
    fun icon(tab: Int, openTab: Int): Float =
        start(tab, openTab) + (size(tab, openTab) - if (tab == openTab) nameRooms[tab] else 0f) / 2

    companion object {
        const val COUNT = 4

        /** Nothing that is touched is smaller. */
        const val LEAST_TAB = 48f

        private fun sideRoom(length: Float) = length / 2 - HALF_TALK - BAR_END

        /** The most that a name with its gap can have in a bar of this [length]. */
        fun mostNameRoom(length: Float, nameEnd: Float, leastTab: Float = LEAST_TAB): Float =
            sideRoom(length) - leastTab - TAB_ICON - 2 * nameEnd

        /** How long a bar must be for names of this size. */
        fun lengthFor(nameRoom: Float, nameEnd: Float, leastTab: Float): Float =
            2 * (HALF_TALK + BAR_END + leastTab + TAB_ICON + nameRoom + 2 * nameEnd)
    }
}
