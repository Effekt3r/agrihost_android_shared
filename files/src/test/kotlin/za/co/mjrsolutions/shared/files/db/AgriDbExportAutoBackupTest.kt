package za.co.mjrsolutions.shared.files.db

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import za.co.mjrsolutions.shared.files.AgriFiles
import za.co.mjrsolutions.shared.files.FilesConfig
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class AgriDbExportAutoBackupTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var db: SQLiteDatabase
    private val user = ExportUser("Willie Snr", "williesnr", "65")
    private val autoDir: File get() = File(app.filesDir, AgriDbExport.AUTO_BACKUP_DIR)

    @Before
    fun setUp() {
        AgriFiles.init(app, FilesConfig("mr", "AGRIHOST_TEST_mr", { "williesnr" }, { "Willie Snr" }, "9.0.2", 9002, "za.co.x.agrihost",
            userServerIdProvider = { "65" }, dbVersionProvider = { 26 }))
        db = app.openOrCreateDatabase("agrihost_mr", 0, null)
        db.execSQL("CREATE TABLE IF NOT EXISTS user (id INTEGER, username TEXT, password TEXT)")
        db.execSQL("DELETE FROM user")
        db.execSQL("INSERT INTO user VALUES (65, 'williesnr', 's3cret')")
        autoDir.deleteRecursively()
    }

    @After
    fun tearDown() {
        db.close()
        AgriFiles.resetForTest()
    }

    private fun spec() = DbExportSpec(
        database = { db },
        dbEntryName = "agrihost_mr.db",
        scrubSql = listOf("UPDATE user SET password = ''"),
        infoText = { _, u -> "Agrihost database export\nUser: ${u?.fullName}\n" },
        extraEntries = { mapOf("section_flags.txt" to "a\t1\n") }
    )

    private fun zipsIn(dir: File): List<File> = dir.listFiles { _, n -> n.endsWith(".zip") }?.toList() ?: emptyList()

    @Test
    fun `autoBackup writes a receive zip the console labels pre_receive_order_backup`() {
        val zip = assertNotNull(AgriDbExport.autoBackup(app, spec(), user, "receive"))
        assertEquals(autoDir, zip.parentFile)
        assertTrue(zip.name.startsWith("agrihost_db_receive_AGRIHOST_TEST_mr_Willie_Snr_65_"), zip.name)
        assertEquals("pre_receive_order_backup", AgriDbExport.kindOf(zip.name))
        assertTrue(File(zip.path + ".sha256").exists())
        assertTrue(AgriDbExport.pendingZips(app).contains(zip))
    }

    @Test
    fun `kindOf labels a delete backup pre_delete_backup`() {
        assertEquals("pre_delete_backup",
            AgriDbExport.kindOf("agrihost_db_delete_GEMOEDSRUS_Oosthuizen_Franna_1485_20261116_124034.zip"))
    }

    @Test
    fun `an unchanged database is not backed up twice`() {
        assertNotNull(AgriDbExport.autoBackup(app, spec(), user, "receive"))
        assertNull(AgriDbExport.autoBackup(app, spec(), user, "delete"))
        assertEquals(1, zipsIn(autoDir).size)
    }

    @Test
    fun `a changed database is backed up again`() {
        assertNotNull(AgriDbExport.autoBackup(app, spec(), user, "receive"))
        db.execSQL("INSERT INTO user VALUES (66, 'franna', 'x')")
        assertNotNull(AgriDbExport.autoBackup(app, spec(), user, "receive"))
        assertEquals(2, zipsIn(autoDir).size)
    }

    @Test
    fun `uploaded backups beyond the newest five are removed and an unsent one is kept`() {
        autoDir.mkdirs()
        val now = System.currentTimeMillis()
        // i = 1 is the oldest; all seven are marked uploaded.
        val uploaded = (1..7).map { i ->
            File(autoDir, "agrihost_db_receive_old_$i.zip").apply {
                writeText("old $i")
                setLastModified(now - (100 - i) * 60_000L)
                File(path + AgriDbExport.UPLOADED_SUFFIX).createNewFile()
            }
        }
        val unsent = File(autoDir, "agrihost_db_receive_unsent.zip").apply {
            writeText("unsent")
            setLastModified(now - 200 * 60_000L)
        }

        assertNotNull(AgriDbExport.autoBackup(app, spec(), user, "receive"))

        assertFalse(uploaded[0].exists())
        assertFalse(File(uploaded[0].path + AgriDbExport.UPLOADED_SUFFIX).exists())
        assertFalse(uploaded[1].exists())
        (2..6).forEach { assertTrue(uploaded[it].exists(), uploaded[it].name) }
        assertTrue(unsent.exists())
    }

    @Test
    fun `the menu export is unchanged - it still replaces the previous one`() {
        val first = AgriDbExport.export(app, spec(), user)
        val second = AgriDbExport.export(app, spec(), user)
        assertFalse(first.exists() && first != second)
        assertTrue(second.exists())
    }
}
