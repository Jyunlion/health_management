package io.github.jyunlion.healthhub.backup

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface BackupDocuments {
    suspend fun read(document: Uri): ByteArray

    suspend fun write(document: Uri, content: ByteArray)

    suspend fun delete(document: Uri)
}

class SystemBackupDocuments(
    private val resolver: ContentResolver,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BackupDocuments {
    override suspend fun read(document: Uri): ByteArray = guarded(BackupProblem.UNREADABLE) {
        resolver.openInputStream(document)?.use(::readBounded) ?: throw BackupException(BackupProblem.UNREADABLE)
    }

    override suspend fun write(document: Uri, content: ByteArray) = guarded(BackupProblem.NOT_WRITTEN) {
        val stream = resolver.openOutputStream(document, "wt") ?: throw BackupException(BackupProblem.NOT_WRITTEN)
        stream.use { it.write(content) }
    }

    override suspend fun delete(document: Uri) {
        withContext(dispatcher) {
            try {
                DocumentsContract.deleteDocument(resolver, document)
            } catch (_: FileNotFoundException) {
                false
            } catch (_: UnsupportedOperationException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
    }

    private fun readBounded(source: InputStream): ByteArray {
        val content = ByteArrayOutputStream()
        val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = source.read(chunk)
            if (count < 0) return content.toByteArray()
            content.write(chunk, 0, count)
            if (content.size() > MAX_BYTES) throw BackupException(BackupProblem.NOT_A_BACKUP)
        }
    }

    private suspend fun <T> guarded(problem: BackupProblem, block: () -> T): T = withContext(dispatcher) {
        try {
            block()
        } catch (_: IOException) {
            throw BackupException(problem)
        } catch (_: SecurityException) {
            throw BackupException(problem)
        }
    }

    private companion object {
        const val MAX_BYTES = 200 * 1024 * 1024
    }
}
