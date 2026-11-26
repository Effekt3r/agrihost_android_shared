package za.co.mjrsolutions.shared.auth

import android.content.Context
import android.content.SharedPreferences

/**
 * Opens one of the encrypted login stores. A store this install can no longer decrypt is emptied and opened again:
 * Android restored it from a backup but its key stayed in the old install's Keystore, and every start crashed in
 * Application.onCreate (Crashlytics 3915725a, Gemoedsrus 10.0.30). Emptying the file also drops the keysets that
 * EncryptedSharedPreferences keeps in it, so a fresh keyset is made under this install's key and the assessor only
 * logs in again. If even that fails the app runs without the store: nothing in it is needed to start.
 */
internal object EncryptedPrefs {

    fun open(context: Context, name: String, create: () -> SharedPreferences): SharedPreferences? {
        try {
            return create()
        } catch (e: Exception) {
            report(e)
        }
        context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        return try {
            create()
        } catch (e: Exception) {
            report(e)
            null
        }
    }

    private fun report(e: Exception) {
        try {
            com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().recordException(e)
        } catch (_: Throwable) {
            // Crashlytics is compileOnly here: absent in unit tests and in builds without it.
        }
    }
}
