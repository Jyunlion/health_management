package io.github.jyunlion.healthhub.lock

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLockTest {
    private var elapsed = 0L
    private val setting = FakeLockSetting(enabled = true)
    private val lock = AppLock(setting) { elapsed }

    private fun leaveFor(millis: Long) {
        lock.left()
        elapsed += millis
        lock.returned()
    }

    @Test
    fun `starts locked only when enabled`() {
        assertEquals(true, lock.locked.value)
        assertEquals(false, AppLock(FakeLockSetting()) { 0 }.locked.value)
    }

    @Test
    fun `locks again after more than a minute away`() {
        lock.unlock()
        leaveFor(60_000)
        assertEquals(false, lock.locked.value)
        leaveFor(60_001)
        assertEquals(true, lock.locked.value)
    }

    @Test
    fun `a slow system prompt does not lock again after success`() {
        lock.left()
        elapsed += 120_000
        lock.unlock()
        lock.returned()
        assertEquals(false, lock.locked.value)
    }

    @Test
    fun `returning quickly does not unlock`() {
        leaveFor(1_000)
        assertEquals(true, lock.locked.value)
    }

    @Test
    fun `turning it off unlocks and is remembered`() {
        lock.setEnabled(false)
        assertEquals(false, lock.locked.value)
        assertEquals(false, setting.enabled)
        leaveFor(120_000)
        assertEquals(false, lock.locked.value)
    }
}
