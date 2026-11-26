package za.co.mjrsolutions.shared.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import javax.crypto.AEADBadTagException
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * A login store this install can no longer decrypt - Android restored it from a backup, but its key stayed in the
 * old install's Keystore - crashed the app at every start (Crashlytics 3915725a, Gemoedsrus 10.0.30, SM-T225N).
 */
@RunWith(RobolectricTestRunner::class)
class EncryptedPrefsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun plain(name: String): SharedPreferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    @Test
    fun `an unreadable store is deleted and opened again empty`() {
        plain("restored_store").edit().putString("api_token", "from the backup").commit()
        var attempts = 0

        val prefs = EncryptedPrefs.open(context, "restored_store") {
            attempts++
            if (attempts == 1) throw AEADBadTagException("Signature/MAC verification failed")
            plain("restored_store")
        }

        assertNotNull(prefs)
        assertNull(prefs.getString("api_token", null))
        assertEquals(2, attempts)
    }

    @Test
    fun `a readable store opens once and keeps what it holds`() {
        plain("good_store").edit().putString("api_token", "tok").commit()
        var attempts = 0

        val prefs = EncryptedPrefs.open(context, "good_store") {
            attempts++
            plain("good_store")
        }

        assertEquals("tok", prefs?.getString("api_token", null))
        assertEquals(1, attempts)
    }

    @Test
    fun `a store that cannot be opened at all leaves the app running without it`() {
        val prefs = EncryptedPrefs.open(context, "broken_store") {
            throw AEADBadTagException("Signature/MAC verification failed")
        }

        assertNull(prefs)
    }
}
