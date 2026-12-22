package com.trektalk.app

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

enum class Destination(
    val route: String,
    @param:StringRes val label: Int,
    @param:StringRes val placeholder: Int,
    @param:DrawableRes val icon: Int,
) {
    Trek("trek", R.string.trek, R.string.trek_placeholder, R.drawable.ic_trek),
    Squad("squad", R.string.squad, R.string.squad_placeholder, R.drawable.ic_squad),
    History("history", R.string.history, R.string.history_placeholder, R.drawable.ic_history),
    ;

    companion object {
        val Start = Trek
    }
}
