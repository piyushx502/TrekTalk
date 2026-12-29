package com.trektalk.app.push

import android.content.Intent
import android.content.pm.PackageManager
import com.trektalk.app.MainActivity
import com.trektalk.app.StartedByTest
import com.trektalk.app.stopApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** What Android offers when the icon of the app is held. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = StartedByTest::class)
class SosShortcutTest {
    private val app = RuntimeEnvironment.getApplication()

    @After
    fun stop() = stopApp()

    /** Android reads the same file, from the part of the app that its icon opens. */
    private fun intents(): List<Intent> {
        val icon = checkNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName)?.component)
        val info = app.packageManager.getActivityInfo(icon, PackageManager.GET_META_DATA)
        val file = checkNotNull(info.metaData).getInt("android.app.shortcuts")
        val found = mutableListOf<Intent>()
        app.resources.getXml(file).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType == XmlPullParser.START_TAG && xml.name == "intent") {
                    found += Intent.parseIntent(app.resources, xml, xml)
                }
            }
        }
        return found
    }

    @Test
    fun `the held icon offers one way to the SOS button, and it only opens the page`() {
        val sos = intents().single()
        assertEquals(MainActivity::class.java.name, sos.component?.className)
        assertEquals(app.packageName, sos.component?.packageName)
        assertEquals(Tap.TrekTab, tapOf(sos))
        assertNull("it is no invite", sos.data)
    }
}
