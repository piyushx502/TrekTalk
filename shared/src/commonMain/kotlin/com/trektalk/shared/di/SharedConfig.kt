package com.trektalk.shared.di

/** The server of this build. Both are empty if it has none; then everything works except squads. */
class SharedConfig(val serverUrl: String, val serverKey: String) {
    val hasServer: Boolean get() = serverUrl.isNotEmpty() && serverKey.isNotEmpty()
}
