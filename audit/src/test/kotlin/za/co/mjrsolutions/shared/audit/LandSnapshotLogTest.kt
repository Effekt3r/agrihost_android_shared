package za.co.mjrsolutions.shared.audit

import com.google.firebase.firestore.FieldValue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LandSnapshotLogTest {

    private val docs = mutableListOf<Map<String, Any?>>()
    private val config = AuditConfig("GEMOEDSRUS", { "Oosthuizen, Franna" }, appVersion = "10.0.25",
        applicationId = "za.co.mjrsolutions.hael_agrihost.gemoedsrus")

    private var written = 0

    private fun log(writer: (Map<String, Any?>, Runnable) -> Unit = { doc, done -> docs.add(doc); done.run() }) =
        LandSnapshotLog(writer, { 1_794_829_684_454L }, { config })

    private val scope = SnapshotScope(
        userServerId = "1485", username = "franna", userFullName = "Oosthuizen, Franna",
        reportServerId = "6191", reportNumber = "4863", landServerId = "161985", landLocalId = "26",
        landName = "LD4-3", cropAppId = "5"
    )

    @Test
    fun `log writes one land_snapshots document with the record and who, what and where`() {
        log().log(scope, "{\"landId\":\"161985\"}", "abc123", "crop_form_left", 6, listOf("content://media/1", ""),
            "{\"rowid\":26}", "[{\"rowid\":1,\"oorspronklikePlante\":\"55\"}]") { written++ }
        val doc = docs.single()
        assertEquals(1, written)
        assertEquals(
            setOf("client", "applicationId", "appVersion", "user", "username", "userName", "reportServerId",
                "reportNumber", "landIdServer", "landId", "landName", "cropAppId", "trigger", "testCount",
                "recordSha256", "recordBytes", "record", "landRow", "testRows", "closingPhotoUris", "clientTimeMs",
                "timestamp"),
            doc.keys
        )
        assertEquals("GEMOEDSRUS", doc["client"])
        assertEquals("10.0.25", doc["appVersion"])
        assertEquals("1485", doc["user"])
        assertEquals("franna", doc["username"])
        assertEquals("Oosthuizen, Franna", doc["userName"])
        assertEquals("6191", doc["reportServerId"])
        assertEquals("4863", doc["reportNumber"])
        assertEquals("161985", doc["landIdServer"])
        assertEquals("26", doc["landId"])
        assertEquals("LD4-3", doc["landName"])
        assertEquals("5", doc["cropAppId"])
        assertEquals("crop_form_left", doc["trigger"])
        assertEquals(6, doc["testCount"])
        assertEquals("abc123", doc["recordSha256"])
        assertEquals(19, doc["recordBytes"])
        assertEquals("{\"landId\":\"161985\"}", doc["record"])
        assertEquals("{\"rowid\":26}", doc["landRow"])
        assertEquals("[{\"rowid\":1,\"oorspronklikePlante\":\"55\"}]", doc["testRows"])
        assertEquals(listOf("content://media/1"), doc["closingPhotoUris"])
        assertEquals(1_794_829_684_454L, doc["clientTimeMs"])
        assertEquals(FieldValue.serverTimestamp(), doc["timestamp"])
    }

    @Test
    fun `a blank record writes nothing`() {
        log().log(scope, "", "x", "land_saved", 0, emptyList(), null, null) { written++ }
        log().log(scope, null, "x", "land_saved", 0, emptyList(), null, null, null)
        assertTrue(docs.isEmpty())
        assertEquals(0, written)
    }

    @Test
    fun `a failing write never reaches the caller`() {
        log { _, _ -> throw IllegalStateException("offline") }.log(scope, "{}", "x", "land_saved", 0, emptyList(), null, null) { written++ }
        assertEquals(0, written)
    }
}
