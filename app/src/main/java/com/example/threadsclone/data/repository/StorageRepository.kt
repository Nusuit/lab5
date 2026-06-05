package com.example.threadsclone.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

class StorageRepository(private val context: Context) {
    suspend fun uploadPostImages(uid: String, imageUris: List<Uri>): Result<List<String>> = runCatching {
        imageUris.map { uri -> encodeImage(uri, maxSize = 720, quality = 55) }
    }

    suspend fun uploadAvatar(uid: String, imageUri: Uri): Result<String> = runCatching {
        encodeImage(imageUri, maxSize = 360, quality = 60)
    }

    private suspend fun encodeImage(uri: Uri, maxSize: Int, quality: Int): String = withContext(Dispatchers.IO) {
        val bitmap = context.contentResolver.openInputStream(uri).use { stream ->
            BitmapFactory.decodeStream(stream) ?: error("Cannot decode selected image.")
        }
        val scaled = bitmap.scaleDown(maxSize)
        val output = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
        if (scaled !== bitmap) scaled.recycle()
        bitmap.recycle()
        val base64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        "data:image/jpeg;base64,$base64"
    }

    private fun Bitmap.scaleDown(maxSize: Int): Bitmap {
        val longest = maxOf(width, height)
        if (longest <= maxSize) return this
        val ratio = min(maxSize.toFloat() / width, maxSize.toFloat() / height)
        val newWidth = (width * ratio).roundToInt().coerceAtLeast(1)
        val newHeight = (height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(this, newWidth, newHeight, true)
    }
}
