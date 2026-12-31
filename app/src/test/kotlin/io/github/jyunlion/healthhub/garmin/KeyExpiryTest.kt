package io.github.jyunlion.healthhub.garmin

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeyExpiryTest {
    @Test
    fun `changes are on disk before the app restarts`() {
        val context = CommitCounting(ApplicationProvider.getApplicationContext())
        val expiry = KeyExpiry(context)
        expiry.set(LocalDate.of(2026, 6, 1))
        expiry.set(null)
        assertEquals(2, context.commits)
    }

    private class CommitCounting(base: Context) : ContextWrapper(base) {
        var commits = 0

        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
            val stored = super.getSharedPreferences(name, mode)
            return object : SharedPreferences by stored {
                override fun edit(): SharedPreferences.Editor {
                    val editor = stored.edit()
                    return object : SharedPreferences.Editor by editor {
                        override fun commit(): Boolean = editor.commit().also { commits++ }
                    }
                }
            }
        }
    }
}
