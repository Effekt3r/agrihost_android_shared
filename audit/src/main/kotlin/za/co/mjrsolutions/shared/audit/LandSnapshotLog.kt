package za.co.mjrsolutions.shared.audit

import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

/** Whose land a snapshot is and where it sits. Every id as the app stores it (strings). */
data class SnapshotScope @JvmOverloads constructor(
    val userServerId: String? = null,
    val username: String? = null,
    val userFullName: String? = null,
    val reportServerId: String? = null,
    val reportNumber: String? = null,
    val landServerId: String? = null,
    val landLocalId: String? = null,
    val landName: String? = null,
    val cropAppId: String? = null
)

/**
 * An exact off-tablet copy of one land as the tablet holds it: [log] writes one land_snapshots
 * document with the land's send record (the app's own upload JSON for that land and its tests), so
 * work that is lost on a tablet can be rebuilt exactly. One new document per change; history is kept.
 *
 * Never throws into the caller; a failed write, or one the server refuses, goes to Crashlytics.
 * Firestore queues the write while offline and sends it on any connection.
 */
class LandSnapshotLog internal constructor(
    private val writer: (Map<String, Any?>, Runnable) -> Unit,
    private val clock: () -> Long,
    private val configProvider: () -> AuditConfig?
) {
    /** For the apps: writes to Firestore, versions and client from [AgriAudit.init]'s config. */
    constructor() : this(
        { doc, written ->
            FirebaseFirestore.getInstance().collection(COLLECTION).add(doc)
                .addOnSuccessListener { written.run() }
                .addOnFailureListener { e -> report(e) }
        },
        System::currentTimeMillis,
        { AgriAudit.config }
    )

    /**
     * @param record the land's send record as JSON; nothing is written when it is blank
     * @param recordSha256 SHA-256 of the record and rows, so a rebuild can tell identical snapshots apart cheaply
     * @param trigger what saved the land (land_saved, crop_form_left, ...)
     * @param closingPhotoUris the land's closing photos, kept as references instead of base64
     * @param landRow the land's own database row (every column) as JSON: what the tablet stores,
     *                not only what a send carries
     * @param testRows the land's test rows (every column) as a JSON array: values captured but
     *                 not yet calculated are here even when the send record lacks them
     * @param onWritten run once the server has the document (not when the write is only queued or
     *                  refused), so the caller can remember what it already sent
     */
    fun log(scope: SnapshotScope, record: String?, recordSha256: String?, trigger: String?,
            testCount: Int, closingPhotoUris: List<String?>, landRow: String?, testRows: String?,
            onWritten: Runnable?) {
        try {
            if (record.isNullOrBlank()) return
            val config = configProvider()
            val doc = HashMap<String, Any?>()
            doc["client"] = config?.clientId ?: ""
            doc["applicationId"] = config?.applicationId ?: ""
            doc["appVersion"] = config?.appVersion ?: ""
            doc["user"] = scope.userServerId
            doc["username"] = scope.username
            doc["userName"] = scope.userFullName
            doc["reportServerId"] = scope.reportServerId
            doc["reportNumber"] = scope.reportNumber
            doc["landIdServer"] = scope.landServerId
            doc["landId"] = scope.landLocalId
            doc["landName"] = scope.landName
            doc["cropAppId"] = scope.cropAppId
            doc["trigger"] = trigger
            doc["testCount"] = testCount
            doc["recordSha256"] = recordSha256
            doc["recordBytes"] = record.toByteArray(Charsets.UTF_8).size
            doc["record"] = record
            doc["landRow"] = landRow
            doc["testRows"] = testRows
            doc["closingPhotoUris"] = closingPhotoUris.filterNotNull().filter { it.isNotBlank() }
            doc["clientTimeMs"] = clock()
            doc["timestamp"] = FieldValue.serverTimestamp()
            writer(doc) { try { onWritten?.run() } catch (t: Throwable) { report(t) } }
        } catch (t: Throwable) {
            report(t)
        }
    }

    companion object {
        const val COLLECTION = "land_snapshots"

        private fun report(t: Throwable) {
            try {
                com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance()
                    .recordException(RuntimeException("LandSnapshotLog.log failed", t))
            } catch (ignored: Throwable) {
                try { Log.e("LandSnapshotLog", "log failed", t) } catch (alsoIgnored: Throwable) { }
            }
        }
    }
}
