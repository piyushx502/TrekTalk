package com.trektalk.app.view.components

import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.trektalk.app.R
import com.trektalk.app.view.navigation.BottomNavOptions

/** The tabs. The squad's tab has a dot while [isSomeoneWaiting] to be accepted. */
@Composable
fun BottomNavBar(selected: BottomNavOptions?, isSomeoneWaiting: Boolean, onOpen: (BottomNavOptions) -> Unit) {
    val waitingText = stringResource(R.string.someone_waiting)
    NavigationBar {
        BottomNavOptions.entries.forEach { option ->
            NavigationBarItem(
                selected = option == selected,
                onClick = { onOpen(option) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (option == BottomNavOptions.Squad && isSomeoneWaiting) {
                                Badge(Modifier.semantics { contentDescription = waitingText })
                            }
                        },
                    ) {
                        // The visible label already names the tab for screen readers.
                        Icon(painterResource(option.icon), contentDescription = null)
                    }
                },
                label = { Text(stringResource(option.label)) },
            )
        }
    }
}
