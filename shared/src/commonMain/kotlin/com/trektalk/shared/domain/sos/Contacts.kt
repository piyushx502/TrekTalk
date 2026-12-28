package com.trektalk.shared.domain.sos

import kotlinx.serialization.Serializable

/** More would cost more, and reach Android's limit for texts. */
const val MAX_CONTACTS = 5

/** Somebody who gets a text during an SOS. The [number] tells who it is. The names are saved, so they never change. */
@Serializable
data class SosContact(val number: String, val name: String = "")

/** Shorter numbers are compared only as a whole, because different people could have the same last digits. */
private const val LEAST_DIGITS = 7
private const val LONGEST_COUNTRY_CODE = 3

/** The digits after + or 00, or null for a number without its country. */
private fun abroad(number: String): String? = when {
    number.startsWith('+') -> number.drop(1)
    number.startsWith("00") -> number.drop(2)
    else -> null
}

/** Also if only one of them is written with its country, such as +91 98765 43210 and 098765 43210. */
fun isSameNumber(one: String, other: String): Boolean {
    val first = dialable(one)
    val second = dialable(other)
    if (first == second) return true
    val firstAbroad = abroad(first)
    val secondAbroad = abroad(second)
    if (firstAbroad != null && secondAbroad != null) return firstAbroad == secondAbroad
    val home = (if (firstAbroad == null) first else second).trimStart('0')
    if (home.length < LEAST_DIGITS) return false
    val whole = firstAbroad ?: secondAbroad ?: return home == second.trimStart('0')
    return whole.endsWith(home) && whole.length - home.length <= LONGEST_COUNTRY_CODE
}

/** Only numbers with a digit, none of them twice, and [MAX_CONTACTS] at most. The order stays. */
fun List<SosContact>.cleaned(): List<SosContact> = fold(emptyList<SosContact>()) { list, contact ->
    if (dialable(contact.number).isEmpty() || list.hasNumber(contact.number)) list else list + contact
}.take(MAX_CONTACTS)

/** Whether somebody else than the one at [index] already has this number. */
fun List<SosContact>.hasNumber(number: String, index: Int? = null): Boolean =
    withIndex().any { (at, contact) -> at != index && isSameNumber(contact.number, number) }

/** Changes the one at [index], or adds one if it is null. A number that is there twice changes nothing. */
fun List<SosContact>.saved(contact: SosContact, index: Int? = null): List<SosContact> = when {
    dialable(contact.number).isEmpty() || hasNumber(contact.number, index) -> this
    index == null -> (this + contact).take(MAX_CONTACTS)
    else -> mapIndexed { at, old -> if (at == index) contact else old }
}

/** One place up with -1, and down with 1. */
fun List<SosContact>.moved(index: Int, by: Int): List<SosContact> {
    val to = index + by
    if (index !in indices || to !in indices) return this
    return toMutableList().also { it.add(to, it.removeAt(index)) }
}

/** What the trek start and the row on its own save: the first contact. Without a digit, the first one is removed. */
fun List<SosContact>.withFirst(number: String): List<SosContact> {
    if (dialable(number).isEmpty()) return drop(1)
    val old = firstOrNull()
    val name = old?.takeIf { isSameNumber(it.number, number) }?.name.orEmpty()
    return (listOf(SosContact(number, name)) + drop(1)).cleaned()
}
