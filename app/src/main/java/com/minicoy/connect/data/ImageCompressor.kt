package com.minicoy.connect.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shrinks photos before upload so islanders don't spend mobile data on huge files. */
object ImageCompressor {

    suspend fun compress(context: Context, uri: Uri, maxSide: Int, quality: Int = 82): ByteArray =
        withContext(Dispatchers.IO) {
            val output = decode(context, uri, maxSide)
            ByteArrayOutputStream().use { out ->
                output.compress(Bitmap.CompressFormat.JPEG, quality, out)
                output.recycle()
                out.toByteArray()
            }
        }

    /** The photo the right way up, with its longer side at most [maxSide]. */
    suspend fun load(context: Context, uri: Uri, maxSide: Int): Bitmap = withContext(Dispatchers.IO) { decode(context, uri, maxSide) }

    private fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not an image" }

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2

        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Could not read image")

        val rotation = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        val scale = minOf(1f, maxSide.toFloat() / max(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation)
        }
        val output = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (output !== decoded) decoded.recycle()
        return output
    }

    /**
     * Cuts out what a crop window shows and saves it in the app's cache. The window is [windowW] by
     * [windowH]; the photo's centre sits [dx], [dy] from the window's centre, turned by [quarterTurns]
     * and enlarged by [scale]. [name] says what it's for ("avatar", "cover"); older cuts are cleared.
     */
    suspend fun crop(
        context: Context, photo: Bitmap, windowW: Float, windowH: Float, dx: Float, dy: Float, scale: Float, quarterTurns: Int, outWidth: Int, name: String,
    ): Uri = withContext(Dispatchers.IO) {
        // Never blow a small photo up; the upload would only get bigger, not sharper.
        val width = minOf(outWidth.toFloat(), windowW / scale).roundToInt().coerceAtLeast(64)
        val height = (width * windowH / windowW).roundToInt().coerceAtLeast(1)
        val k = width / windowW
        val cut = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(cut).apply {
            // See-through images get a white background, since the result is a JPEG.
            drawColor(Color.WHITE)
            translate(width / 2f, height / 2f)
            scale(k, k)
            translate(dx, dy)
            rotate(quarterTurns * 90f)
            scale(scale, scale)
            drawBitmap(photo, -photo.width / 2f, -photo.height / 2f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        }
        val dir = File(context.cacheDir, "crops").apply { mkdirs() }
        val file = File(dir, "$name-${System.currentTimeMillis()}.jpg")
        file.outputStream().use { cut.compress(Bitmap.CompressFormat.JPEG, 93, it) }
        cut.recycle()
        dir.listFiles()?.filter { it.name.startsWith("$name-") && it != file }?.forEach { it.delete() }
        Uri.fromFile(file)
    }
}
