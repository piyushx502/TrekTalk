package com.trektalk.design.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.trektalk.design.theme.LocalPageColors

/** Words on a page that stand back: a detail, a hint or an explanation. */
@Composable
fun QuietText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodySmall,
    textAlign: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
) = Text(
    text, modifier, LocalPageColors.current.quiet, style = style, textAlign = textAlign, maxLines = maxLines,
    overflow = overflow,
)

/** Words on a page that are read first, such as a name. */
@Composable
fun MainText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleSmall,
    textAlign: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
) = Text(
    text, modifier, LocalPageColors.current.content, style = style, textAlign = textAlign, maxLines = maxLines,
    overflow = overflow,
)
