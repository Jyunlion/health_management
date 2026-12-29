package io.github.jyunlion.healthhub.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.room.RoomDatabase
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class StoredDatabase(val name: String, val live: () -> RoomDatabase, val open: (File) -> RoomDatabase)

class BackupFiles(context: Context) {
    val snapshot = context.cacheDir.resolve("backup-snapshot")
    val checked = context.noBackupFilesDir.resolve("restore-checked")
    val ready = context.noBackupFilesDir.resolve("restore-ready")
    private val databases = context.getDatabasePath("journal.db").parentFile

    fun applyPendingRestore(): Boolean {
        snapshot.deleteRecursively()
        checked.deleteRecursively()
        val files = ready.listFiles() ?: return false
        val target = checkNotNull(databases).apply { mkdirs() }
        files.forEach { file ->
            sideFiles.forEach { target.resolve(file.name + it).delete() }
            if (!file.renameTo(target.resolve(file.name))) return false
        }
        ready.deleteRecursively()
        return true
    }

    companion object {
        val sideFiles = listOf("-wal", "-shm", "-journal")
    }
}

class BackupStore(
    private val files: BackupFiles,
    private val databases: List<StoredDatabase>,
    private val appVersion: Long,
    private val archive: BackupArchive = BackupArchive(),
    private val now: () -> Instant = Instant::now,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun export(password: String): ByteArray = withContext(dispatcher) {
        val folder = files.snapshot.fresh()
        try {
            val copies = databases.associate { database ->
                val copy = folder.resolve(database.name)
                database.live().openHelper.writableDatabase.execSQL("VACUUM INTO ?", arrayOf(copy.path))
                database.name to copy.readBytes()
            }
            archive.seal(BackupContents(now(), appVersion, copies), password)
        } catch (_: SQLiteException) {
            throw BackupException(BackupProblem.NOT_WRITTEN)
        } catch (_: IOException) {
            throw BackupException(BackupProblem.NOT_WRITTEN)
        } finally {
            folder.deleteRecursively()
        }
    }

    suspend fun check(sealed: ByteArray, password: String): Instant = withContext(dispatcher) {
        val contents = archive.open(sealed, password)
        if (contents.appVersion > appVersion) throw BackupException(BackupProblem.NEWER_VERSION)
        if (contents.files.keys != databases.map(StoredDatabase::name).toSet()) {
            throw BackupException(BackupProblem.DAMAGED)
        }
        val folder = files.checked.fresh()
        var valid = false
        try {
            databases.forEach { database ->
                val file = folder.resolve(database.name)
                file.writeBytes(contents.files.getValue(database.name))
                checkDatabase(database, file)
            }
            valid = true
        } catch (_: SQLiteException) {
            throw BackupException(BackupProblem.DAMAGED)
        } catch (_: IllegalStateException) {
            throw BackupException(BackupProblem.DAMAGED)
        } catch (_: IOException) {
            throw BackupException(BackupProblem.NOT_WRITTEN)
        } finally {
            if (!valid) folder.deleteRecursively()
        }
        contents.createdAt
    }

    suspend fun useChecked(): Boolean = withContext(dispatcher) {
        files.ready.deleteRecursively()
        files.checked.renameTo(files.ready)
    }

    suspend fun discardChecked() {
        withContext(dispatcher) { files.checked.deleteRecursively() }
    }

    suspend fun clearDatabases() = withContext(dispatcher) {
        databases.forEach { it.live().clearAllTables() }
    }

    private fun checkDatabase(database: StoredDatabase, file: File) {
        val intact = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { plain ->
            plain.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
        }
        if (!intact) throw BackupException(BackupProblem.DAMAGED)
        val opened = database.open(file)
        try {
            opened.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        } finally {
            opened.close()
        }
        file.parentFile?.listFiles { found -> found.name !in databases.map(StoredDatabase::name) }
            ?.forEach { it.delete() }
    }

    private fun File.fresh(): File = apply {
        deleteRecursively()
        if (!mkdirs()) throw BackupException(BackupProblem.NOT_WRITTEN)
    }
}
