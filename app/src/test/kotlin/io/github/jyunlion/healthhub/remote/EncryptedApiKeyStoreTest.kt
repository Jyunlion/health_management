package io.github.jyunlion.healthhub.remote

import java.security.KeyStoreException
import javax.crypto.KeyGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EncryptedApiKeyStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.root.resolve("key") }

    private fun newKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun `stores the key encrypted and forgets it on clear`() = runTest {
        val secret = newKey()
        val store = EncryptedApiKeyStore(file, "alias", { secret })
        assertNull(store.read())
        assertEquals(true, store.write("synthetic-key"))
        assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains("synthetic-key"))
        assertEquals("synthetic-key", store.read())
        store.clear()
        assertEquals(false, store.isStored())
        assertNull(store.read())
    }

    @Test
    fun `an unreadable file counts as no key`() = runTest {
        EncryptedApiKeyStore(file, "alias", ::newKey).write("synthetic-key")
        val other = EncryptedApiKeyStore(file, "alias", ::newKey)
        assertNull(other.read())
        assertEquals(true, other.isStored())
        file.writeBytes(byteArrayOf(1, 2))
        assertNull(EncryptedApiKeyStore(file, "alias", ::newKey).read())
    }

    @Test
    fun `a broken key store is reported`() = runTest {
        assertEquals(false, EncryptedApiKeyStore(file, "alias", { throw KeyStoreException() }).write("synthetic-key"))
    }
}
