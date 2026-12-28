package com.trektalk.app.sos

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.trektalk.shared.domain.sos.EmergencyText
import com.trektalk.shared.domain.sos.TextKind
import com.trektalk.shared.domain.sos.TextOutcome
import com.trektalk.shared.domain.sos.TextReadiness
import com.trektalk.shared.domain.sos.TextTicket
import com.trektalk.shared.domain.trek.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowSmsManager
import org.robolectric.shadows.ShadowSubscriptionManager

private const val NUMBER = "+919876543210"
private const val NOW = 1_800_000_000L

/** The phone is imitated on the PC. Nothing here can send a real text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 34], application = Application::class)
class PhoneTextSenderTest {
    private val app = RuntimeEnvironment.getApplication()
    private var manager: SmsManager? = null
    private val sender = PhoneTextSender(app) { sim -> app.smsManager(sim).also { manager = it } }
    private val place = TrackPoint(1, 1, (NOW - 600) * 1000, 30.13673, 79.194, 6f, null, null, null)

    @Before
    fun giveSim() {
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, true)
        shadowOf(app.packageManager).setSystemFeature("android.hardware.telephony.messaging", true)
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)
        useSim(1)
    }

    private fun useSim(id: Int) {
        ShadowSmsManager.setDefaultSmsSubscriptionId(id)
        ShadowSubscriptionManager.setDefaultSmsSubscriptionId(id)
    }

    private fun lastSent() = shadowOf(manager).lastSentMultipartTextMessageParams

    @Test
    fun `a text goes to the number, says where the person is, and fits into one SMS`() {
        // Robolectric does not know the SIM for texts of Android 10.
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.Q) assertEquals(TextReadiness.Ready, sender.readiness())
        assertNull(sender.send(EmergencyText.Help(place, NOW), NUMBER, TextTicket(-5, TextKind.Help, 1)))
        val sent = lastSent()
        assertEquals(NUMBER, sent.destinationAddress)
        assertEquals(
            "I need help. My position 10 min ago: 30.13673,79.19400 https://www.google.com/maps?q=30.13673,79.19400",
            sent.parts.joinToString(""),
        )
        assertTrue(sent.parts.joinToString("").length <= 160)
        assertEquals("every part tells its result", sent.parts.size, sent.sentIntents.size)
        val result = shadowOf(sent.sentIntents.first())
        assertEquals(TextResultReceiver::class.java.name, result.savedIntent.component?.className)
        assertFalse("the number", "98765" in result.savedIntent.dataString.orEmpty())

        sender.send(EmergencyText.Safe, NUMBER, TextTicket(-5, TextKind.Safe, 1))
        assertEquals("I am safe now. The SOS is over.", lastSent().parts.joinToString(""))
        assertFalse("each try has its own result", lastSent().sentIntents.first() == sent.sentIntents.first())
        for (line in ShadowLog.getLogs()) assertFalse(line.msg, "98765" in line.msg.orEmpty())
    }

    @Test
    fun `it counts as many parts as it then gives to the phone`() {
        for (text in listOf(EmergencyText.Help(place, NOW), EmergencyText.Help(null, NOW), EmergencyText.Safe)) {
            val parts = sender.parts(text)
            sender.send(text, NUMBER, TextTicket(-5, TextKind.Help, 1))
            assertEquals("$text", lastSent().parts.size, parts)
            assertEquals("$text", 1, parts)
        }
    }

    @Test
    fun `it knows when it cannot text`() {
        shadowOf(app).denyPermissions(Manifest.permission.SEND_SMS)
        assertEquals(TextReadiness.NotAllowed, sender.readiness())
        shadowOf(app).grantPermissions(Manifest.permission.SEND_SMS)

        useSim(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        val phone = shadowOf(app.getSystemService(TelephonyManager::class.java))
        phone.setPhoneCount(2)
        phone.setSimState(0, TelephonyManager.SIM_STATE_ABSENT)
        phone.setSimState(1, TelephonyManager.SIM_STATE_ABSENT)
        assertEquals(TextReadiness.NoSim, sender.readiness())
        phone.setSimState(0, TelephonyManager.SIM_STATE_READY)
        phone.setSimState(1, TelephonyManager.SIM_STATE_READY)
        assertEquals(TextReadiness.SimNotChosen, sender.readiness())

        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_TELEPHONY, false)
        assertEquals(TextReadiness.Impossible, sender.readiness())
    }

    @Test
    fun `a version without the permission in its manifest never asks and never texts`() {
        shadowOf(app.packageManager).getInternalMutablePackageInfo(app.packageName).requestedPermissions = emptyArray()
        assertEquals(TextReadiness.Impossible, sender.readiness())
    }

    @Test
    fun `without signal it goes on, and what is final is final`() {
        assertEquals(TextOutcome.Sent, outcomeOf(Activity.RESULT_OK))
        for (code in listOf(
            SmsManager.RESULT_ERROR_NO_SERVICE, SmsManager.RESULT_ERROR_RADIO_OFF, SmsManager.RESULT_RIL_SIM_ABSENT,
        )) {
            assertEquals(TextOutcome.NoSignal, outcomeOf(code))
        }
        for (code in listOf(
            SmsManager.RESULT_ERROR_GENERIC_FAILURE, SmsManager.RESULT_NETWORK_REJECT, 138, 9_999,
            Activity.RESULT_CANCELED,
        )) {
            assertEquals("$code", TextOutcome.Refused, outcomeOf(code))
        }
        for (code in listOf(SmsManager.RESULT_ERROR_NULL_PDU, SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED)) {
            assertEquals(TextOutcome.Never, outcomeOf(code))
        }
    }
}
