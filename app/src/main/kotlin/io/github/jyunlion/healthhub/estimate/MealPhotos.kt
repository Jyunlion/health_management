package io.github.jyunlion.healthhub.estimate

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.max
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface PhotoReader {
    suspend fun read(photo: Uri, smallPrint: Boolean = false): ByteArray?
}

class MealPhotos(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : PhotoReader {
    private val taken = context.cacheDir.resolve("meal-photo/taken.jpg")

    fun placeForCamera(): Uri {
        taken.parentFile?.mkdirs()
        taken.delete()
        return FileProvider.getUriForFile(context, context.packageName + ".photos", taken)
    }

    fun takenPhoto(): Uri? = if (taken.exists()) Uri.fromFile(taken) else null

    fun discardTaken() {
        taken.delete()
    }

    override suspend fun read(photo: Uri, smallPrint: Boolean): ByteArray? = withContext(dispatcher) {
        try {
            val maxEdge = if (smallPrint) MAX_LABEL_EDGE else MAX_EDGE
            val source = ImageDecoder.createSource(context.contentResolver, photo)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > maxEdge) {
                    decoder.setTargetSize(
                        max(1, info.size.width * maxEdge / longest),
                        max(1, info.size.height * maxEdge / longest),
                    )
                }
            }
            ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, output)
                output.toByteArray()
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } finally {
            discardTaken()
        }
    }

    private companion object {
        const val MAX_EDGE = 1_024
        const val MAX_LABEL_EDGE = 1_568
        const val QUALITY = 85
    }
}
