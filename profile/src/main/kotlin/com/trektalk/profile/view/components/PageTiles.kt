package com.trektalk.profile.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R

/** The two pages behind Profile. With large text they stand below each other. */
@Composable
internal fun PageTiles(onStatistics: () -> Unit, onSettings: () -> Unit) {
    val statistics: @Composable (Modifier) -> Unit = {
        PageTile(
            R.drawable.ic_profile_statistics, stringResource(R.string.profile_statistics),
            stringResource(R.string.profile_statistics_text), onStatistics, it,
        )
    }
    val settings: @Composable (Modifier) -> Unit = {
        PageTile(
            R.drawable.ic_profile_settings, stringResource(R.string.profile_settings),
            stringResource(R.string.profile_settings_text), onSettings, it,
        )
    }
    if (isLargeText()) {
        Column(Modifier, Arrangement.spacedBy(10.dp)) {
            statistics(Modifier.fillMaxWidth())
            settings(Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
            statistics(Modifier.weight(1f).fillMaxHeight())
            settings(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun PageTile(
    @DrawableRes icon: Int, title: String, detail: String, onClick: () -> Unit, modifier: Modifier,
) {
    val page = LocalPageColors.current
    Column(
        modifier.background(page.card, RoundedCornerShape(28.dp))
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        Arrangement.spacedBy(3.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.padding(bottom = Space.xs).size(26.dp), tint = page.content)
        Text(title, color = page.content, style = MaterialTheme.typography.titleSmall)
        Text(detail, color = page.quiet, style = MaterialTheme.typography.bodySmall)
    }
}
