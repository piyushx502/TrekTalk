package com.trektalk.profile.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.shared.domain.trek.TrekRecord
import com.trektalk.shared.domain.trek.TrekSums

/** The best treks. Each one opens its page. [sums] is null until every trek is worked out. */
@Composable
internal fun RecordsCard(sums: TrekSums?, onTrek: (Long) -> Unit) = Column {
    CardHead(stringResource(R.string.profile_records), Modifier.padding(bottom = 6.dp))
    RecordRow(
        R.drawable.ic_profile_way, stringResource(R.string.profile_longest_trek), sums?.longest, ::kilometersText,
        onTrek,
    )
    RecordRow(
        DesignR.drawable.ic_up, stringResource(R.string.profile_most_climb), sums?.mostClimb, ::metersText, onTrek,
    )
    RecordRow(
        DesignR.drawable.ic_top, stringResource(R.string.profile_highest_place), sums?.highest, ::metersText, onTrek,
    )
}

/** Screen readers get all of it together. [text] writes the metres of the [record], which is null if not known. */
@Composable
private fun RecordRow(
    @DrawableRes icon: Int, title: String, record: TrekRecord?, text: (Double) -> String, onTrek: (Long) -> Unit,
) {
    val page = LocalPageColors.current
    val isLarge = isTextLarge()
    val value = record?.let { text(it.value) }
    val open = { if (record != null) onTrek(record.trekId) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp)
            .tap(stringResource(R.string.profile_open_trek), open.takeIf { record != null })
            .padding(horizontal = Space.xs, vertical = Space.xs),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(26.dp), tint = page.content)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            MainText(title)
            if (record != null) QuietText(weekdayText(record.startedAt))
            if (isLarge) Figure(value)
        }
        if (!isLarge) Figure(value)
        if (record != null) Chevron(20.dp, page.quiet)
    }
}
