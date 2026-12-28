package com.trektalk.shared.data.phone

import com.trektalk.shared.domain.sos.EmergencyText
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.sos.TextTicket

/** Stands in for the SIM card and the phone company. It only writes down what it was given. */
class FakeTextSender : TextSender {
    class Given(val text: EmergencyText, val number: String, val ticket: TextTicket)

    var readiness = TextReadiness.NotAllowed
    val given = mutableListOf<Given>()

    /** Thrown when a text is given, as SMS code of a phone may do. */
    var error: RuntimeException? = null

    /** The phone does not even take it. */
    var refusal: TextOutcome? = null

    override fun readiness() = readiness

    /** How many parts every text has. */
    var parts = 1

    override fun parts(text: EmergencyText) = parts

    override fun send(text: EmergencyText, number: String, ticket: TextTicket): TextOutcome? {
        given += Given(text, number, ticket)
        error?.let { throw it }
        return refusal
    }
}
