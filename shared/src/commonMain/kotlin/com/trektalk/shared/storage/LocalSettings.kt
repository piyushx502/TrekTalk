package com.trektalk.shared.storage

/** Small values that stay on the phone between app starts. */
interface LocalSettings {
    fun text(name: String): String?

    /** Null removes the value. With [safely], this returns only after the value is really saved. */
    fun setText(name: String, value: String?, safely: Boolean = false)

    fun texts(name: String): Set<String>
    fun setTexts(name: String, values: Set<String>)

    fun flag(name: String): Boolean
    fun setFlag(name: String, value: Boolean)

    /** All of them or, if the app is closed at this moment, none. */
    fun remove(vararg names: String)
}

/** Locks text so that only this app on this phone can read it. */
interface SecretBox {
    fun lock(text: String): String

    /** Null if the text cannot be unlocked any more. */
    fun unlock(locked: String): String?
}
