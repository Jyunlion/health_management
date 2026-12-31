package io.github.jyunlion.healthhub.estimate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MealPhotosTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val photos = MealPhotos(context, Dispatchers.Unconfined)
    private val file = context.cacheDir.resolve("meal-photo/taken.jpg")

    @Test
    fun `a photo is made smaller and the original is deleted`() = runTest {
        assertEquals("content", photos.placeForCamera().scheme)
        assertNull(photos.takenPhoto())
        file.outputStream().use {
            Bitmap.createBitmap(3_000, 1_500, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }
        val bytes = checkNotNull(photos.read(checkNotNull(photos.takenPhoto())))
        val sent = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(1_024 to 512, sent.width to sent.height)
        assertFalse(file.exists())
    }

    @Test
    fun `a broken photo is reported and deleted`() = runTest {
        file.parentFile?.mkdirs()
        file.writeText("not a photo")
        assertNull(photos.read(Uri.fromFile(file)))
        assertFalse(file.exists())
    }
}
