package com.trektalk.design.components

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview

/** Shows a screen in the ways that most often break it. Wrap the content in the theme and a surface. */
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Large text", showBackground = true, fontScale = 2f)
@Preview(name = "Landscape", showBackground = true, widthDp = 800, heightDp = 360)
annotation class ScreenPreviews
