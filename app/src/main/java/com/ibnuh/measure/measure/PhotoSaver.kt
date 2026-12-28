package com.ibnuh.measure.measure

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume

/** Saves what [view] shows, plus whatever [drawOver] adds, to the photo gallery. */
suspend fun savePhoto(context: Context, view: SurfaceView, drawOver: (Canvas) -> Unit): Boolean {
    if (view.width == 0 || view.height == 0 || !view.holder.surface.isValid) return false
    val bitmap = createBitmap(view.width, view.height)
    val copied = suspendCancellableCoroutine { done ->
        PixelCopy.request(view, bitmap, { done.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
    }
    if (!copied) return false
    drawOver(Canvas(bitmap))
    return withContext(Dispatchers.IO) { store(context, bitmap) }
}

private fun store(context: Context, bitmap: Bitmap): Boolean {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "Measure_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Measure")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val written = resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (written != true) throw IOException("Could not write the image")
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
        true
    } catch (e: IOException) {
        Log.w("PhotoSaver", "Saving failed", e)
        resolver.delete(uri, null, null)
        false
    }
}
