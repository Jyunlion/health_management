package io.github.jyunlion.healthhub.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class ThemeTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = "notnight")
    fun `theme stays dark when the phone uses light mode`() {
        var background = Color.White
        compose.setContent { HealthHubTheme { background = MaterialTheme.colorScheme.background } }
        compose.waitForIdle()
        assertTrue(background.luminance() < 0.05f)
    }

    @Test
    fun `every text size uses digits of equal width`() {
        var features = emptyList<String?>()
        compose.setContent {
            HealthHubTheme {
                val styles = with(MaterialTheme.typography) { listOf(headlineSmall, titleMedium, bodyLarge, bodyMedium) }
                features = styles.map { it.fontFeatureSettings }
            }
        }
        compose.waitForIdle()
        assertEquals(List(4) { "tnum" }, features)
    }
}
