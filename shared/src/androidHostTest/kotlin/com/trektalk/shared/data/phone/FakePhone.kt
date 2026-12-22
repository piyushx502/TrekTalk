package com.trektalk.shared.data.phone

class FakePhone : PhoneStatus {
    var places = KnownPlaces(null, null)

    override fun batteryPercent() = 50
    override fun knownPlaces() = places
}
