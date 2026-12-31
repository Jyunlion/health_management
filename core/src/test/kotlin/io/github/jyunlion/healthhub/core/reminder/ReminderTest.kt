package io.github.jyunlion.healthhub.core.reminder

import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReminderTest {
    private val nine = LocalTime.of(21, 0)

    private fun at(text: String) = ZonedDateTime.parse("2026-03-10T$text+08:00[Asia/Taipei]")

    @Test
    fun `the next reminder is later today or tomorrow, never now`() {
        assertEquals(at("21:00:00"), nextReminder(at("20:59:59"), nine))
        assertEquals(at("21:00:00").plusDays(1), nextReminder(at("21:00:00"), nine))
    }

    @Test
    fun `an alarm that slipped past midnight is not shown for the new day`() {
        assertTrue(needsReminder(at("21:12:00"), nine, emptyList()))
        assertFalse(needsReminder(at("00:10:00"), nine, emptyList()))
    }

    @Test
    fun `breakfast alone does not silence the evening reminder but a late meal does`() {
        val breakfast = at("08:00:00").toInstant()
        assertTrue(needsReminder(at("21:00:00"), nine, listOf(breakfast)))
        assertFalse(needsReminder(at("21:00:00"), nine, listOf(breakfast, at("16:00:00").toInstant())))
    }
}
