package com.trektalk.profile.view.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trektalk.design.theme.LocalBarColors
import com.trektalk.design.theme.LocalPageColors
import com.trektalk.design.theme.Space
import com.trektalk.design.theme.onHead
import com.trektalk.design.theme.quietOnHead

/** A mint square with a sign, a name and a line below it. About begins with this. */
@Composable
internal fun HeadRow(
    title: String, detail: String, @DrawableRes icon: Int, modifier: Modifier = Modifier,
) {
    val page = LocalPageColors.current
    val type = MaterialTheme.typography
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.l), Alignment.CenterVertically) {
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
