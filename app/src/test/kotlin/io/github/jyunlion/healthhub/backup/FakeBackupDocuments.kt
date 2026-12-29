package io.github.jyunlion.healthhub.backup

import android.net.Uri

class FakeBackupDocuments : BackupDocuments {
    val stored = mutableMapOf<Uri, ByteArray>()
    var writable = true

    override suspend fun read(document: Uri) = stored[document] ?: throw BackupException(BackupProblem.UNREADABLE)

    override suspend fun write(document: Uri, content: ByteArray) {
        if (!writable) throw BackupException(BackupProblem.NOT_WRITTEN)
        stored[document] = content
    }

    override suspend fun delete(document: Uri) {
        stored.remove(document)
    }
}
