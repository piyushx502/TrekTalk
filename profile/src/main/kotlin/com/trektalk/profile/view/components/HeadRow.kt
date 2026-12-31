package com.trektalk.profile.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.theme.*

/** A mint square with a sign, a name and a line below it. About begins with this. */
@Composable
internal fun HeadRow(title: String, detail: String, @DrawableRes icon: Int) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Row(
        Modifier.semantics(mergeDescendants = true) { }.fillMaxWidth(),
        Arrangement.spacedBy(Space.l), Alignment.CenterVertically,
    ) {
        val sign = LocalBarColors.current
        Box(
            Modifier.size(68.dp).background(sign.mark, RoundedCornerShape(25.dp)).clearAndSetSemantics { },
            Alignment.Center,
        ) {
            Icon(painterResource(icon), null, Modifier.size(42.dp), tint = sign.onMark)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(
                title, color = page.onHead, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = type.headlineMedium.copy(fontSize = 26.sp, lineHeight = 30.sp),
            )
            Text(detail, color = page.quietOnHead, style = type.bodySmall)
        }
    }
}
