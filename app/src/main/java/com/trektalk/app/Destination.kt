package com.trektalk.app

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.trektalk.app.data.Trek
import com.trektalk.app.squad.Squad

enum class Destination(
    val route: String,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
) {
    Trek("trek", R.string.trek, R.drawable.ic_trek),
    Squad("squad", R.string.squad, R.drawable.ic_squad),
    History("history", R.string.history, R.drawable.ic_history),
    ;

    companion object {
        val Start = Trek
    }
}
