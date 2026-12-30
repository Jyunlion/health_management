package io.github.jyunlion.healthhub.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jyunlion.healthhub.core.journal.Entry
import io.github.jyunlion.healthhub.core.journal.EntryKind
import io.github.jyunlion.healthhub.core.journal.EntryRules
import io.github.jyunlion.healthhub.core.synced.Source
import io.github.jyunlion.healthhub.journal.JournalDatabase
import io.github.jyunlion.healthhub.journal.RoomJournalRepository
import io.github.jyunlion.healthhub.synced.RoomSyncedRepository
import io.github.jyunlion.healthhub.synced.SyncBatch
import io.github.jyunlion.healthhub.synced.SyncedDatabase
import io.github.jyunlion.healthhub.synced.sampleWeight
import io.github.jyunlion.healthhub.weight.RoomWeightRepository
import io.github.jyunlion.healthhub.weight.weightAt
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class BackupStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val now = Instant.parse("2026-03-10T04:00:00Z")
    private val day = LocalDate.of(2026, 3, 10)
    private val files = BackupFiles(context)
    private val exports = ExportLog(context) { now }
    private val archive = BackupArchive(iterations = 1_000)
    private var journal = journal("journal.db")
    private var synced = synced("synced.db")

    private fun journal(name: String) = Room.databaseBuilder(context, JournalDatabase::class.java, name).build()

    private fun synced(name: String) = Room.databaseBuilder(context, SyncedDatabase::class.java, name).build()

    private fun store(appVersion: Long = 5) = BackupStore(
        files,
        listOf(
            StoredDatabase("journal.db", { journal }, { journal(it.path) }),
            StoredDatabase("synced.db", { synced }, { synced(it.path) }),
        ),
        appVersion,
        archive,
        { now },
        Dispatchers.Unconfined,
    )

    private fun entry(id: String) = EntryRules.quickEntry(id, EntryKind.CRAVING, now, ZoneId.of("Asia/Taipei"))

    private suspend fun entries() = RoomJournalRepository(journal.entries()).recentDays(5).first().map(Entry::id)

    private suspend fun fill() {
        RoomJournalRepository(journal.entries()).save(entry("kept"))
        RoomWeightRepository(journal.weights()).save(weightAt(now, 60.5))
        RoomSyncedRepository(synced.synced())
            .replace(Source.GARMIN, SyncBatch.Weights(day..day, listOf(sampleWeight(day))), now)
    }

    private fun restart(): Boolean {
        journal.close()
        synced.close()
        val restored = BackupFiles(context).applyPendingRestore()
        journal = journal("journal.db")
        synced = synced("synced.db")
        return restored
    }

    private fun problem(sealed: ByteArray, password: String = "password", appVersion: Long = 5): BackupProblem? = try {
        runBlocking { store(appVersion).check(sealed, password) }
        null
    } catch (failure: BackupException) {
        failure.problem
    }

    private fun leftovers() = listOf(files.snapshot, files.checked, files.ready).filter(File::exists)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        journal.close()
        synced.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `restoring brings back exactly what was exported`() = runBlocking {
        fill()
        val sealed = store().export("password")
        assertEquals(emptyList<File>(), leftovers())
        RoomJournalRepository(journal.entries()).delete("kept")
        RoomJournalRepository(journal.entries()).save(entry("later"))

        assertEquals(now, store().check(sealed, "password"))
        assertEquals(listOf("later"), entries())
        assertTrue(store().useChecked())
        assertTrue(restart())

        assertEquals(listOf("kept"), entries())
        assertEquals(60.5, RoomWeightRepository(journal.weights()).latest().first()?.kilograms ?: 0.0, 0.0)
        assertEquals(sampleWeight(day), RoomSyncedRepository(synced.synced()).latestWeight().first()?.value)
        assertEquals(emptyList<File>(), leftovers())
        assertFalse(restart())
    }

    @Test
    fun `an interrupted swap is finished on the next start`() = runBlocking {
        fill()
        store().check(store().export("password"), "password")
        RoomJournalRepository(journal.entries()).save(entry("later"))
        store().useChecked()
        journal.close()
        val target = context.getDatabasePath("journal.db")
        BackupFiles.sideFiles.forEach { File(target.path + it).delete() }
        assertTrue(files.ready.resolve("journal.db").renameTo(target))

        assertTrue(restart())
        assertEquals(listOf("kept"), entries())
        assertEquals(sampleWeight(day), RoomSyncedRepository(synced.synced()).latestWeight().first()?.value)
    }

    @Test
    fun `an unconfirmed restore is dropped on the next start`() = runBlocking {
        fill()
        store().check(store().export("password"), "password")
        RoomJournalRepository(journal.entries()).save(entry("later"))
        assertFalse(restart())
        assertEquals(setOf("kept", "later"), entries().toSet())
        assertEquals(emptyList<File>(), leftovers())
    }

    @Test
    fun `unusable backups are refused and leave nothing behind`() = runBlocking {
        fill()
        val sealed = store().export("password")
        val good = archive.open(sealed, "password")
        fun with(files: Map<String, ByteArray>) = archive.seal(good.copy(files = files), "password")

        assertEquals(BackupProblem.WRONG_PASSWORD_OR_DAMAGED, problem(sealed, "passwore"))
        assertEquals(BackupProblem.NEWER_VERSION, problem(sealed, appVersion = 4))
        assertEquals(BackupProblem.DAMAGED, problem(with(good.files - "synced.db")))
        assertEquals(BackupProblem.DAMAGED, problem(with(good.files + ("../evil" to ByteArray(1)))))
        assertEquals(BackupProblem.DAMAGED, problem(with(good.files + ("journal.db" to ByteArray(4_096) { 7 }))))
        assertEquals(
            BackupProblem.DAMAGED,
            problem(with(good.files + ("journal.db" to good.files.getValue("synced.db")))),
        )
        assertEquals(emptyList<File>(), leftovers())
        assertEquals(listOf("kept"), entries())
    }

    @Test
    fun `a backup keeps its schema version`() = runBlocking {
        fill()
        val copy = context.cacheDir.resolve("copy.db")
        copy.writeBytes(archive.open(store().export("password"), "password").files.getValue("journal.db"))
        val version = SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
        assertEquals(journal.openHelper.readableDatabase.version, version)
    }

    @Test
    fun `a failed export removes the unfinished file`() {
        val documents = FakeBackupDocuments().apply { writable = false }
        val document = Uri.parse("content://synthetic/backup")
        documents.stored[document] = ByteArray(0)
        val model = BackupViewModel(store(), documents, exports) {}
        model.choosePassword("password")
        model.exportTo(document)
        assertEquals(BackupStep.Failed(BackupProblem.NOT_WRITTEN), model.step.value)
        assertEquals(0, documents.stored.size)
        assertEquals(null, model.lastExport.value)
    }

    @Test
    fun `deleting stops the sources before clearing`() = runBlocking {
        fill()
        val model = BackupViewModel(store(), FakeBackupDocuments(), exports) {
            RoomJournalRepository(journal.entries()).save(entry("written while stopping"))
        }
        model.confirmDelete()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
        while (model.step.value is BackupStep.Working && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(10, TimeUnit.MILLISECONDS)
            Thread.sleep(10)
        }
        assertEquals(BackupStep.Restarting(RestartNotice.DELETED), model.step.value)
        assertEquals(emptyList<String>(), entries())
        assertEquals(null, RoomSyncedRepository(synced.synced()).latestWeight().first())
    }

    @Test
    fun `an incomplete deletion is reported as such`() {
        val model = BackupViewModel(store(), FakeBackupDocuments(), exports) { throw SQLiteException("synthetic") }
        model.confirmDelete()
        assertEquals(BackupStep.Failed(BackupProblem.NOT_DELETED), model.step.value)
    }
}
