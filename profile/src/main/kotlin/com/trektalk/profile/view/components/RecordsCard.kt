package com.trektalk.profile.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import com.trektalk.shared.domain.trek.TrekRecord
import com.trektalk.shared.domain.trek.TrekSums

/** The best treks. Each one opens its page. [sums] is null until every trek is worked out. */
@Composable
internal fun RecordsCard(sums: TrekSums?, onTrek: (Long) -> Unit) = Column {
    CardHead(stringResource(R.string.profile_records), Modifier.padding(bottom = 6.dp))
    val longest = sums?.longest
    RecordRow(
        R.drawable.ic_profile_way, stringResource(R.string.profile_longest_trek), longest,
        longest?.let { kilometersText(it.value) }, onTrek,
    )
    val climb = sums?.mostClimb
    RecordRow(
        DesignR.drawable.ic_up, stringResource(R.string.profile_most_climb), climb,
        climb?.let { metersText(it.value) }, onTrek,
    )
    val highest = sums?.highest
    RecordRow(
        DesignR.drawable.ic_top, stringResource(R.string.profile_highest_place), highest,
        highest?.let { metersText(it.value) }, onTrek,
    )
}

/** Screen readers get all of it together. */
@Composable
private fun RecordRow(
    @DrawableRes icon: Int, title: String, record: TrekRecord?, value: String?, onTrek: (Long) -> Unit,
) {
    val page = LocalPageColors.current
    val isLarge = isLargeText()
    val touch = if (record == null) {
        Modifier.semantics(mergeDescendants = true) { }
    } else {
        Modifier.clickable(
            interactionSource = null, indication = null, role = Role.Button,
            onClickLabel = stringResource(R.string.profile_open_trek),
        ) { onTrek(record.trekId) }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).then(touch)
            .padding(horizontal = Space.xs, vertical = Space.xs),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(26.dp), tint = page.content)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title, color = page.content, style = MaterialTheme.typography.titleSmall)
            if (record != null) {
                Text(dayText(record.startedAt), color = page.quiet, style = MaterialTheme.typography.bodySmall)
            }
            if (isLarge) Figure(value)
        }
        if (!isLarge) Figure(value)
        if (record != null) {
            Icon(painterResource(DesignR.drawable.ic_chevron), null, Modifier.size(20.dp), tint = page.quiet)
        }
    }
}
