package com.trektalk.trek.view.components

import com.trektalk.shared.domain.squad.TrekCompany
import com.trektalk.shared.domain.trek.TrackingMode

/** What the Trek tab knows about the user and their phone. The trek itself is in the state. */
data class TrekUser(
    /** Whether the app may know the location. */
    val isAllowed: Boolean,
    val isDenied: Boolean,
    /** Whether the number of an emergency contact is saved. */
    val hasContact: Boolean,
    /** Whether the phone itself sends the texts to the contact. */
    val textsItself: Boolean = false,
    /** Chosen in Profile. Without one, the mode is asked before each trek. */
    val usualMode: TrackingMode? = null,
)

/** Everything that can be done on the Trek tab. Nothing has a default, so that no button can be forgotten. */
data class TrekActions(
    val onAllow: () -> Unit,
    val onSettings: () -> Unit,
    val onFollowPhone: () -> Unit,
    /** Asked right before a trek starts. */
    val mayStart: () -> Boolean,
    val onStart: (TrackingMode, TrekCompany, asked: Set<Long>?) -> Unit,
    val onCompany: (TrekCompany, asked: Set<Long>?) -> Unit,
    val onChangeMode: (TrackingMode) -> Unit,
    val onFinish: () -> Unit,
    val onFinishInterrupted: () -> Unit,
    /** Opens the page of a saved trek. */
    val onLook: (Long) -> Unit,
    val onCloseSaved: () -> Unit,
    val onContact: (String) -> Unit,
    val onContactName: (String) -> Unit,
    val onTrail: (Long) -> Unit,
    val join: JoinWays,
)

/** What can be done about the trek of a squad that this phone is not on. The texts are roomIds. */
data class JoinWays(
    /** Only opens the question. */
    val onAsk: (String) -> Unit,
    val onJoin: (String, TrackingMode) -> Unit,
    val onNotComing: (String) -> Unit,
    /** The question is over, whatever the answer was. */
    val onAnswered: () -> Unit,
)

/** Buttons that do nothing. Only for previews and tests, which change the few they need with `copy`. */
val NoTrekActions = TrekActions(
    onAllow = {}, onSettings = {}, onFollowPhone = {}, mayStart = { true }, onStart = { _, _, _ -> },
    onCompany = { _, _ -> }, onChangeMode = {}, onFinish = {}, onFinishInterrupted = {}, onLook = {},
    onCloseSaved = {}, onContact = {}, onContactName = {}, onTrail = {},
    join = JoinWays(onAsk = {}, onJoin = { _, _ -> }, onNotComing = {}, onAnswered = {}),
)
