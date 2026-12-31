package com.trektalk.profile.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trektalk.design.components.*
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
    if (isTextLarge()) {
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
        modifier.background(page.card, RoundedCornerShape(28.dp)).tap(label = null, onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        Arrangement.spacedBy(3.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.padding(bottom = Space.xs).size(26.dp), tint = page.content)
        MainText(title)
        QuietText(detail)
    }
}
