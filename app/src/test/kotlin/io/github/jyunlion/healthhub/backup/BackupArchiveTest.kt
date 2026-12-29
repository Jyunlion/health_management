package io.github.jyunlion.healthhub.backup

import java.time.Instant
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupArchiveTest {
    private val archive = BackupArchive(iterations = 1_000)
    private val contents = BackupContents(
        Instant.parse("2026-03-10T04:00:00Z"),
        7,
        mapOf("journal.db" to "synthetic rows".toByteArray(), "synced.db" to ByteArray(5_000) { it.toByte() }),
    )
    private val sealed = archive.seal(contents, "密碼 pässword")

    private fun problem(bytes: ByteArray, password: String = "密碼 pässword") =
        assertThrows(BackupException::class.java) { archive.open(bytes, password) }.problem

    @Test
    fun `round trip keeps everything and hides the content`() {
        val opened = archive.open(sealed, "密碼 pa\u0308ssword")
        assertEquals(contents.createdAt, opened.createdAt)
        assertEquals(7, opened.appVersion)
        assertEquals(contents.files.keys, opened.files.keys)
        contents.files.forEach { (name, bytes) -> assertArrayEquals(bytes, opened.files[name]) }
        assertFalse(sealed.toString(Charsets.ISO_8859_1).contains("journal"))
        assertFalse(sealed.contentEquals(archive.seal(contents, "密碼 pässword")))
    }

    @Test
    fun `wrong password, damage and foreign files are refused`() {
        assertEquals(BackupProblem.WRONG_PASSWORD_OR_DAMAGED, problem(sealed, "other"))
        assertEquals(BackupProblem.WRONG_PASSWORD_OR_DAMAGED, problem(sealed.copyOf(sealed.size - 1)))
        listOf(15, 30, sealed.size / 2, sealed.size - 1).forEach { position ->
            val flipped = sealed.copyOf().also { it[position] = (it[position].toInt() xor 1).toByte() }
            assertEquals(BackupProblem.WRONG_PASSWORD_OR_DAMAGED, problem(flipped))
        }
        assertEquals(BackupProblem.NOT_A_BACKUP, problem(ByteArray(0)))
        assertEquals(BackupProblem.NOT_A_BACKUP, problem("%PDF-1.7 something else entirely, long enough".toByteArray()))
    }

    @Test
    fun `an unknown format or an absurd work factor is refused before decrypting`() {
        assertEquals(BackupProblem.NEWER_VERSION, problem(sealed.copyOf().also { it[9] = 2 }))
        assertEquals(BackupProblem.DAMAGED, problem(sealed.copyOf().also { it[10] = 0x7f }))
    }
}
