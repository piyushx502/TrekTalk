package com.trektalk.shared.data.push

import com.trektalk.shared.network.AppError

/** Stands in for Android's list of notifications. */
class FakeBoard : NoticeBoard {
    val all = linkedMapOf<String, Notice>()

    /** Everything that was ever shown, in order. */
    val log = mutableListOf<Pair<Notice, Manner>>()

    /** How often the notifications were worked out anew. */
    var looks = 0

    override fun shown(): Set<String> {
        looks++
        return all.keys.toSet()
    }

    override fun show(notice: Notice, manner: Manner) {
        all[notice.tag] = notice
        log += notice to manner
    }

    override fun remove(tag: String) {
        all -= tag
    }

    fun wipeAway() = all.clear()

    /** How often a notification made a sound of its own. */
    fun sounds() = log.count { it.second == Manner.Normal && it.first !is Notice.General }
}

class FakeSiren : Siren {
    var rings = false
    var starts = 0

    /** Android refuses to keep a closed app running, if false. */
    var mayHold = true
    var isHolding = false

    override fun ring(on: Boolean) {
        if (on && !rings) starts++
        rings = on
    }

    override fun hold(first: Notice): Boolean {
        isHolding = mayHold
        return mayHold
    }

    override fun letGo() {
        isHolding = false
    }
}

/** Stands in for Google and for Android's settings. */
class FakePushPhone : PushPhone {
    override var service = PushService.Ready
    var allowed = true
    var sosOn = true
    var address = "address 1"
    var hasSignal = true
    var isRegistered = false

    /** Google tells the app its address each time it registers. */
    var onRegistered: (String) -> Unit = {}

    /** How often Google was contacted. */
    var contacts = 0

    override fun isAllowed() = allowed
    override fun isSosOn() = allowed && sosOn

    override suspend fun register(): String {
        contacts++
        if (!hasSignal) throw AppError.Offline()
        isRegistered = true
        onRegistered(address)
        return address
    }

    override suspend fun unregister() {
        contacts++
        isRegistered = false
    }
}
