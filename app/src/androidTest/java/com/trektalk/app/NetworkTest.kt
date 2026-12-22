package com.trektalk.app

import android.security.NetworkSecurityPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Run it on a virtual phone only, like [SoundTest]. */
@RunWith(AndroidJUnit4::class)
class NetworkTest {
    @Test
    fun unencryptedTrafficIsRefused() {
        assertFalse(NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted)
        val refused = assertThrows(IOException::class.java) {
            (URL("http://example.com/").openConnection() as HttpURLConnection).responseCode
        }
        assertTrue("$refused", "Cleartext" in refused.message.orEmpty())
    }
}
