package io.github.jyunlion.healthhub.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.Normalizer
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class BackupProblem { NOT_A_BACKUP, WRONG_PASSWORD_OR_DAMAGED, NEWER_VERSION, DAMAGED, UNREADABLE, NOT_WRITTEN, NOT_DELETED }

class BackupException(val problem: BackupProblem) : Exception(problem.name)

data class BackupContents(val createdAt: Instant, val appVersion: Long, val files: Map<String, ByteArray>)

class BackupArchive(private val iterations: Int = DEFAULT_ITERATIONS) {
    fun seal(contents: BackupContents, password: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = bytes {
            write(magic)
            writeByte(FORMAT)
            writeInt(iterations)
            write(salt)
            write(iv)
        }
        return header + cipher(Cipher.ENCRYPT_MODE, password, salt, iterations, iv, header).doFinal(zip(contents))
    }

    fun open(sealed: ByteArray, password: String): BackupContents {
        if (sealed.size <= HEADER_BYTES || !sealed.copyOf(magic.size).contentEquals(magic)) {
            throw BackupException(BackupProblem.NOT_A_BACKUP)
        }
        val header = DataInputStream(ByteArrayInputStream(sealed, magic.size, HEADER_BYTES - magic.size))
        if (header.readUnsignedByte() > FORMAT) throw BackupException(BackupProblem.NEWER_VERSION)
        val rounds = header.readInt()
        if (rounds !in ACCEPTED_ITERATIONS) throw BackupException(BackupProblem.DAMAGED)
        val salt = ByteArray(SALT_BYTES).also(header::readFully)
        val iv = ByteArray(IV_BYTES).also(header::readFully)
        val plain = try {
            cipher(Cipher.DECRYPT_MODE, password, salt, rounds, iv, sealed.copyOf(HEADER_BYTES))
                .doFinal(sealed, HEADER_BYTES, sealed.size - HEADER_BYTES)
        } catch (_: GeneralSecurityException) {
            throw BackupException(BackupProblem.WRONG_PASSWORD_OR_DAMAGED)
        }
        return unzip(plain)
    }

    private fun cipher(
        mode: Int,
        password: String,
        salt: ByteArray,
        rounds: Int,
        iv: ByteArray,
        header: ByteArray,
    ): Cipher {
        val characters = Normalizer.normalize(password, Normalizer.Form.NFC).toCharArray()
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(characters, salt, rounds, KEY_BITS))
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key.encoded, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(header)
        }
    }

    private fun zip(contents: BackupContents): ByteArray {
        val target = ByteArrayOutputStream()
        ZipOutputStream(target).use { zip ->
            zip.putNextEntry(ZipEntry(INFO))
            zip.write(bytes {
                writeLong(contents.createdAt.toEpochMilli())
                writeLong(contents.appVersion)
            })
            contents.files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
            }
        }
        return target.toByteArray()
    }

    private fun unzip(plain: ByteArray): BackupContents = try {
        val files = ZipInputStream(ByteArrayInputStream(plain)).use { zip ->
            generateSequence(zip::getNextEntry).associate { it.name to zip.readBytes() }
        }
        val info = DataInputStream(ByteArrayInputStream(files[INFO] ?: throw BackupException(BackupProblem.DAMAGED)))
        BackupContents(Instant.ofEpochMilli(info.readLong()), info.readLong(), files - INFO)
    } catch (_: IOException) {
        throw BackupException(BackupProblem.DAMAGED)
    }

    private fun bytes(write: DataOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { DataOutputStream(it).write() }.toByteArray()

    companion object {
        const val DEFAULT_ITERATIONS = 600_000
        private val ACCEPTED_ITERATIONS = 1_000..5_000_000
        private val magic = "HEALTHHUB".toByteArray(Charsets.US_ASCII)
        private const val FORMAT = 1
        private const val SALT_BYTES = 16
        private const val IV_BYTES = 12
        private const val KEY_BITS = 256
        private const val TAG_BITS = 128
        private const val INFO = "info"
        private val HEADER_BYTES = magic.size + 1 + Int.SIZE_BYTES + SALT_BYTES + IV_BYTES
    }
}
