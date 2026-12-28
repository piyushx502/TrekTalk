package com.trektalk.shared.data.phone

import com.trektalk.shared.domain.sos.EmergencyText
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.sos.TextTicket

/** Sends texts over the phone's own SIM card. Only an SOS uses it. */
interface TextSender {
    /** Blocks. */
    fun readiness(): TextReadiness

    /** In how many parts the text goes out. Android counts each of them for its limit. Blocks. */
    fun parts(text: EmergencyText): Int

    /**
     * Gives the text to the phone. What becomes of it is reported later with the [ticket], also after the app was
     * closed. Returns an outcome only if the phone certainly did not take it. After an exception nobody knows. Blocks.
     */
    fun send(text: EmergencyText, number: String, ticket: TextTicket): TextOutcome?
}
