package com.trektalk.shared.domain.chat

/** What is sent of a typed text: without spaces and empty lines at both ends, and not too long. May be empty. */
fun cleanChatText(text: String): String {
    val clean = text.trim()
    if (clean.length <= MAX_CHAT_TEXT) return clean
    // An emoji can have two characters, and half of one cannot be shown.
    val end = if (clean[MAX_CHAT_TEXT - 1].isHighSurrogate()) MAX_CHAT_TEXT - 1 else MAX_CHAT_TEXT
    return clean.substring(0, end).trim()
}

/**
 * The text as it is compared in the search: the same for upper and lower case, in every script. Letter by letter,
 * because the small form of some letters depends on the ones beside them.
 */
fun foldForSearch(text: String): String = buildString(text.length) {
    var i = 0
    while (i < text.length) {
        val isPair = text[i].isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()
        if (isPair) append(text.substring(i, i + 2).lowercase()) else append(text[i].uppercaseChar().lowercaseChar())
        i += if (isPair) 2 else 1
    }
}
