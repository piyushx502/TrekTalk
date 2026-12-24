package com.trektalk.profile.view.components

import android.content.res.AssetManager
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.trektalk.design.components.PageSheet
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.profile.R
import java.io.IOException

private const val FOLDER = "licenses"

internal data class Licence(val name: String, val text: String)

/** Such as Anek Latin for anek-latin-OFL.txt. What is after the last line is the kind of the licence. */
internal fun licenceName(file: String): String =
    file.substringBeforeLast('.').substringBeforeLast('-').split('-')
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

/** The texts that are shipped with the app. This blocks, so call it on a background thread. */
internal fun readLicences(assets: AssetManager): List<Licence> = assets.list(FOLDER).orEmpty().sorted()
    .mapNotNull { file ->
        try {
            val text = assets.open("$FOLDER/$file").bufferedReader().use { it.readText().trim() }
            Licence(licenceName(file), text)
        } catch (_: IOException) {
            null
        }
    }

@Composable
internal fun LicencesSheet(licences: List<Licence>, onClose: () -> Unit) =
    PageSheet(stringResource(R.string.profile_licences), onClose) { LicenceTexts(licences) }

@Composable
internal fun LicenceTexts(licences: List<Licence>) {
    val page = LocalPageColors.current
    for (licence in licences) {
        Text(
            licence.name,
            Modifier.padding(start = Space.xs, end = Space.xs, top = Space.l, bottom = Space.s)
                .semantics { heading() },
            page.content, style = MaterialTheme.typography.titleMedium,
        )
        Text(
            licence.text, Modifier.padding(horizontal = Space.xs), page.quiet,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
