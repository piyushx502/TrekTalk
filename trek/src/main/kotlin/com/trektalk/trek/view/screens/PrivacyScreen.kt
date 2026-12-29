package com.trektalk.trek.view.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardPage
import com.trektalk.design.components.RidgedHead
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.card
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.design.theme.head
import com.trektalk.design.theme.onHead
import com.trektalk.design.theme.quietOnHead
import com.trektalk.trek.R

private val CardPadding = PaddingValues(18.dp)

/** First what never happens, then who gets what: each card is one step further away from this phone. */
@Composable
fun PrivacyScreen(list: LazyListState = rememberLazyListState()) =
    CardPage(stringResource(R.string.privacy), hasBack = true, list = list) {
        card(list, "never", { LocalPageColors.current.head }, PaddingValues(0.dp)) { RidgedHead { Promises() } }
        keeper(list, R.drawable.ic_trek_phone, R.string.privacy_phone) {
            Fact(R.string.privacy_phone_stays, R.string.privacy_phone_text)
        }
        keeper(list, R.drawable.ic_trek_squad, R.string.privacy_squad) {
            Fact(R.string.privacy_squad_always)
            Fact(R.string.privacy_squad_position, R.string.privacy_squad_position_text)
            Fact(R.string.privacy_squad_voice, R.string.privacy_squad_voice_text)
        }
        keeper(list, DesignR.drawable.ic_sms, R.string.privacy_contact) {
            Fact(R.string.privacy_contact_text, R.string.privacy_contact_how)
        }
        keeper(list, R.drawable.ic_trek_server, R.string.privacy_server) {
            Fact(R.string.privacy_server_not, R.string.privacy_server_text)
            Fact(R.string.privacy_server_sees, R.string.privacy_server_sees_text)
            Fact(R.string.privacy_server_keeps, R.string.privacy_server_keeps_text)
        }
        keeper(list, DesignR.drawable.ic_info, R.string.privacy_google) {
            Fact(R.string.privacy_google_gets, R.string.privacy_google_gets_text)
            Fact(R.string.privacy_google_sees, R.string.privacy_google_sees_text)
            Fact(R.string.privacy_google_when, R.string.privacy_google_when_text)
        }
        keeper(list, R.drawable.ic_trek_map, R.string.privacy_map) {
            Fact(R.string.privacy_map_sees, R.string.privacy_map_text)
        }
        keeper(list, R.drawable.ic_trek_bin, R.string.privacy_delete) {
            Fact(R.string.privacy_delete_app, R.string.privacy_delete_app_text)
            Fact(R.string.privacy_delete_leave, R.string.privacy_delete_leave_text)
            Fact(R.string.privacy_delete_last, R.string.privacy_delete_last_text)
        }
    }

@Composable
private fun Promises() {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Text(
            stringResource(R.string.privacy_never), Modifier.semantics { heading() }, page.quietOnHead,
            style = type.labelMedium,
        )
        Column {
            for (promise in listOf(
                R.string.privacy_no_account, R.string.privacy_no_ads, R.string.privacy_no_tracking,
                R.string.privacy_no_selling,
            )) {
                Text(stringResource(promise), color = page.onHead, style = type.headlineMedium)
            }
        }
        Text(stringResource(R.string.privacy_never_text), color = page.quietOnHead, style = type.bodyLarge)
    }
}

/** A card about somebody or something that has a part of what is yours. */
private fun LazyListScope.keeper(
    list: LazyListState, @DrawableRes icon: Int, @StringRes title: Int, facts: @Composable () -> Unit,
) = card(list, "keeper $title", padding = CardPadding) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val sign = LocalBarColors.current
            Box(Modifier.size(48.dp).background(sign.mark, RoundedCornerShape(18.dp)), Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(26.dp), tint = sign.onMark)
            }
            Text(
                stringResource(title), Modifier.weight(1f).semantics { heading() }, LocalPageColors.current.content,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        facts()
    }
}

/** What matters in a few words, and below it the rest. */
@Composable
private fun Fact(@StringRes title: Int, @StringRes text: Int? = null) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Column(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(3.dp)) {
        Text(stringResource(title), color = page.content, style = type.titleSmall)
        if (text != null) Text(stringResource(text), color = page.quiet, style = type.bodyLarge)
    }
}

@ScreenPreviews
@Composable
private fun PrivacyPreview() = TrekTalkTheme { PrivacyScreen() }
