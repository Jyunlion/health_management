package io.github.jyunlion.healthhub.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TEXT = 4.5f
private const val LARGE = 3f

@RunWith(AndroidJUnit4::class)
class SkyTest {
    @get:Rule
    val compose = createComposeRule()

    private val everyTenMinutes = (0 until 24 * 6).map { LocalTime.of(it / 6, it % 6 * 10) } + LocalTime.MAX

    private fun contrast(one: Color, other: Color): Float {
        val (low, high) = listOf(one.luminance(), other.luminance()).sorted()
        return (high + 0.05f) / (low + 0.05f)
    }

    @Test
    fun `the sky moves without jumps and meets itself at midnight`() {
        everyTenMinutes.zipWithNext().forEach { (before, after) ->
            val change = kotlin.math.abs(skyAt(before).horizon.luminance() - skyAt(after).horizon.luminance())
            assertTrue("$before to $after changes by $change", change < 0.08f)
        }
        assertEquals(skyAt(LocalTime.MIDNIGHT), skyAt(LocalTime.MAX))
    }

    @Test
    fun `sun and moon rise and set on the horizon`() {
        assertEquals(0f, heightInSky(LocalTime.of(6, 0).dayFraction()), 0.001f)
        assertEquals(1f, heightInSky(LocalTime.NOON.dayFraction()), 0.001f)
        assertEquals(0f, heightInSky(LocalTime.of(18, 0).dayFraction()), 0.001f)
        assertEquals(1f, heightInSky(LocalTime.MIDNIGHT.dayFraction()), 0.001f)
        assertTrue(LocalTime.NOON.isDaylight())
        assertFalse(LocalTime.of(21, 0).isDaylight())
    }

    @Test
    fun `text stays readable on the sky at any time and on every log button`() {
        var ink = Color.Unspecified
        var muted = Color.Unspecified
        var background = Color.Unspecified
        lateinit var kinds: KindColors
        compose.setContent {
            HealthHubTheme {
                ink = MaterialTheme.colorScheme.onBackground
                muted = MaterialTheme.colorScheme.onSurfaceVariant
                background = MaterialTheme.colorScheme.background
                kinds = LocalKindColors.current
            }
        }
        compose.waitForIdle()
        everyTenMinutes.forEach { time ->
            val sky = skyAt(time)
            assertTrue("title at $time", contrast(ink, lerp(sky.top, sky.upper, 0.9f)) >= TEXT)
            assertTrue("secondary text at $time", contrast(muted, glowAt(time, background)) >= TEXT)
        }
        listOf(kinds.meal, kinds.hunger, kinds.craving, kinds.discomfort).forEach {
            assertTrue("icon on $it", contrast(Color.White, it.top) >= LARGE)
            assertTrue("name on $it", contrast(Color.White, lerp(it.top, it.bottom, 0.6f)) >= TEXT)
        }
    }
}
