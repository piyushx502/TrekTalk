package com.trektalk.profile.view.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.CardPage
import com.trektalk.design.components.PageRow
import com.trektalk.design.components.RidgedHead
import com.trektalk.design.components.ScreenPreviews
import com.trektalk.design.components.card
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.TrekTalkTheme
import com.trektalk.design.theme.head
import com.trektalk.profile.R
import com.trektalk.profile.view.components.HeadRow
import com.trektalk.profile.view.components.Licence
import com.trektalk.profile.view.components.LicencesSheet
import com.trektalk.profile.view.components.readLicences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The licences are read on [io], and only once somebody asks for them. */
@Composable
fun AboutScreen(version: String, io: CoroutineDispatcher = Dispatchers.IO) {
    val list = rememberLazyListState()
    val assets = LocalContext.current.assets
    var showsLicences by rememberSaveable { mutableStateOf(false) }
    CardPage(stringResource(R.string.profile_about_title), hasBack = true, list = list) {
        card(list, "app", { LocalPageColors.current.head }, PaddingValues(0.dp)) {
            RidgedHead {
                HeadRow(
                    stringResource(R.string.profile_trektalk), stringResource(R.string.profile_version, version),
                    R.drawable.ic_profile_trek, Modifier.semantics(mergeDescendants = true) { },
                )
            }
        }
        card(list, "facts", padding = PaddingValues(horizontal = 18.dp, vertical = 6.dp)) {
            Column {
                Fact(stringResource(R.string.profile_your_data), stringResource(R.string.profile_your_data_text))
                Fact(stringResource(DesignR.string.map), stringResource(R.string.profile_map_text))
                Fact(stringResource(R.string.profile_emergency), stringResource(R.string.profile_emergency_text))
            }
        }
        card(list, "licences", padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
            PageRow(
                R.drawable.ic_profile_about, stringResource(R.string.profile_licences),
                stringResource(R.string.profile_licences_text),
                onClick = { showsLicences = true },
            )
        }
    }
    if (showsLicences) {
        val licences by produceState(emptyList<Licence>(), assets) {
            value = withContext(io) { readLicences(assets) }
        }
        LicencesSheet(licences, onClose = { showsLicences = false })
    }
}

@Composable
private fun Fact(title: String, text: String) =
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }.padding(vertical = Space.m)) {
        val page = LocalPageColors.current
        Text(title, color = page.content, style = MaterialTheme.typography.titleSmall)
        Text(text, Modifier.padding(top = 3.dp), page.quiet, style = MaterialTheme.typography.bodyMedium)
    }

@ScreenPreviews
@Composable
private fun AboutPreview() = TrekTalkTheme { AboutScreen("0.8.0") }
