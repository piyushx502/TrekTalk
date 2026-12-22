package com.trektalk.shared.storage

import android.content.Context
import androidx.core.content.edit

/** Keeps the settings in the app's private files. The name of the file must never change. */
class SharedPreferencesSettings(context: Context) : LocalSettings {
    private val preferences = context.getSharedPreferences("squad", Context.MODE_PRIVATE)

    override fun text(name: String): String? = preferences.getString(name, null)

    override fun setText(name: String, value: String?, safely: Boolean) =
        preferences.edit(commit = safely) { putString(name, value) }

    override fun texts(name: String): Set<String> = preferences.getStringSet(name, null).orEmpty().toSet()

    override fun setTexts(name: String, values: Set<String>) =
        preferences.edit(commit = true) { putStringSet(name, values) }

    override fun flag(name: String): Boolean = preferences.getBoolean(name, false)

    override fun setFlag(name: String, value: Boolean) = preferences.edit {
        putBoolean(name, value)
    }

    override fun remove(vararg names: String) = preferences.edit(commit = true) {
        names.forEach(::remove)
    }
}
