package com.trektalk.shared.domain.squad

/** Somebody's picture, as an image file. [version] is the server's number of it, which is new with every change. */
class Portrait(val version: Long, val bytes: ByteArray) {
    override fun equals(other: Any?) = other is Portrait && version == other.version && bytes.contentEquals(other.bytes)
    override fun hashCode() = 31 * version.hashCode() + bytes.contentHashCode()
}
