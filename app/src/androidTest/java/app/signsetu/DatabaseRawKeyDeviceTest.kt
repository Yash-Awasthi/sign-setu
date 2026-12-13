package app.signsetu

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.signsetu.data.session.EventSource
import app.signsetu.data.session.EventType
import app.signsetu.data.session.Profile
import app.signsetu.data.session.SessionDatabase
import app.signsetu.data.session.SessionRepository
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** A database made under the stretched passphrase is re-keyed to the raw key on its next open without losing a row,
 * opens again under the raw key alone, and still refuses any other key. */
@RunWith(AndroidJUnit4::class)
class DatabaseRawKeyDeviceTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SignSetuApp
    private val name = "raw-key-test.db"
    private val key = ByteArray(32) { (it * 5 + 1).toByte() }
    private val marker get() = File(app.getDatabasePath(name).path + "-rawkey")

    @Before
    fun setUp() {
        System.loadLibrary("sqlcipher")
        app.deleteDatabase(name)
        marker.delete()
    }

    @After
    fun tearDown() {
        app.deleteDatabase(name)
        marker.delete()
    }

    @Test
    fun anOldDatabaseIsRekeyedOnceAndKeepsItsRows() = runBlocking<Unit> {
        // Made as every release before this one made it: the key handed to SQLCipher as a passphrase.
        val old = Room.databaseBuilder(app, SessionDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory(key.copyOf()))
            .addMigrations(*SessionDatabase.MIGRATIONS)
            .build()
        val id = SessionRepository(old.dao()).let { repo ->
            repo.start(Profile.ISL_USER, "hi").also { repo.log(it, EventType.NOTE, EventSource.OFFICER, "hi", text = "kept") }
        }
        old.close()

        val first = SessionDatabase.open(app, key.copyOf(), fileName = name)
        assertEquals(listOf("kept"), SessionRepository(first.dao()).eventsNow(id).map { it.text })
        first.close()
        assertTrue("the re-key is recorded", marker.exists())

        val again = SessionDatabase.open(app, key.copyOf(), fileName = name)
        assertEquals(listOf("kept"), SessionRepository(again.dao()).eventsNow(id).map { it.text })
        again.close()

        // The old passphrase no longer opens the file.
        assertThrows(Exception::class.java) {
            Room.databaseBuilder(app, SessionDatabase::class.java, name)
                .openHelperFactory(SupportOpenHelperFactory(key.copyOf()))
                .build().openHelper.writableDatabase
        }
        assertThrows(Exception::class.java) {
            SessionDatabase.open(app, ByteArray(32), fileName = name).openHelper.writableDatabase
        }
    }

    @Test
    fun aMarkerLostAfterTheRekeyStillOpens() = runBlocking<Unit> {
        val db = SessionDatabase.open(app, key.copyOf(), fileName = name)
        val id = SessionRepository(db.dao()).let { repo ->
            repo.start(Profile.ISL_USER, "hi").also { repo.log(it, EventType.NOTE, EventSource.OFFICER, "hi", text = "kept") }
        }
        db.close()
        marker.delete()

        val reopened = SessionDatabase.open(app, key.copyOf(), fileName = name)
        assertEquals(listOf("kept"), SessionRepository(reopened.dao()).eventsNow(id).map { it.text })
        reopened.close()
    }
}
