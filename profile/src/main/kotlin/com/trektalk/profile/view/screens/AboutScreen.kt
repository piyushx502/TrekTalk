package com.trektalk.profile.view.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trektalk.design.R as DesignR
import com.trektalk.design.components.*
import com.trektalk.design.theme.*
import com.trektalk.profile.R
import com.trektalk.profile.view.components.*
import kotlinx.coroutines.*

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
                    R.drawable.ic_profile_trek,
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
        MainText(title)
        QuietText(text, Modifier.padding(top = 3.dp), MaterialTheme.typography.bodyMedium)
    }

@ScreenPreviews
@Composable
private fun AboutPreview() = TrekTalkTheme { AboutScreen("0.8.0") }
