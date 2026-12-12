// Radio Wilma Android - author: Sir Williams, license GNU GPL v3.
// The code was written with the help of an AI assistant (Claude, Anthropic).
package pl.tkiedrowicz.radiowilma

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/** How a picked image is put into the square logo. */
enum class LogoMode { FIT, FILL }

/** Station logos chosen by the user: small square PNG files in the app's private folder (one per station id). */
class LogoStore(private val context: Context) {
    private val dir = File(context.filesDir, "logos").apply { mkdirs() }

    /**
     * File name prefix of a station. Short ids keep the old scheme (letters and digits), so existing logos stay.
     * Long ids (stream addresses) used to be cut at 48 characters, which gave the same prefix, and so the same logo,
     * to different stations of one host; those get a hash of the whole id instead.
     */
    private fun prefix(id: String): String {
        val a = id.filter { it.isLetterOrDigit() }
        if (a.isEmpty()) return "x_"
        if (a.length < 48) return a + "_"
        val h = java.security.MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
        return a.take(24) + h + "_"
    }

    /** Deletes the logo files of all stations except the given ones (also the leftovers of removed stations). */
    fun retainOnly(ids: Collection<String>) {
        val keep = ids.map { prefix(it) }
        dir.listFiles()?.filter { f -> keep.none { f.name.startsWith(it) } }?.forEach { it.delete() }
    }

    /** The newest logo file of the station, or null. The file name carries a timestamp, so a new logo is a new URI. */
    fun file(id: String): File? =
        dir.listFiles()
            ?.filter { it.name.startsWith(prefix(id)) && it.name.endsWith(".png") }
            ?.maxByOrNull { it.name }

    fun bitmap(id: String): Bitmap? = file(id)?.let { BitmapFactory.decodeFile(it.path) }

    /** Name of a picked file (for matching it to a station), or an empty text. */
    fun displayName(uri: Uri): String = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0).orEmpty() else ""
        }.orEmpty()
    } catch (e: Exception) {
        ""
    }

    /** A small preview of a picked image (about 96 px), or null. */
    fun preview(uri: Uri): Bitmap? = decode(uri, 96)

    private fun decode(uri: Uri, target: Int): Bitmap? {
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, target) }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Exception) {
            null
        }
    }

    /** Reads the picked image and stores it as the logo of the station (see [LogoMode]). */
    fun save(id: String, uri: Uri, mode: LogoMode = LogoMode.FIT): Boolean {
        val src = decode(uri, SIZE) ?: return false
        return try {
            store(id, src, mode)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Same as [save], for an image downloaded from the internet (PNG/JPG/WEBP/GIF/ICO bytes). */
    fun saveBytes(id: String, data: ByteArray, mode: LogoMode = LogoMode.FIT): Boolean {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            if (bounds.outWidth < 16 || bounds.outHeight < 16) return false
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, SIZE) }
            val src = BitmapFactory.decodeByteArray(data, 0, data.size, opts) ?: return false
            store(id, src, mode)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun sampleFor(w: Int, h: Int, target: Int): Int {
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= target) sample *= 2
        return sample
    }

    /**
     * Transparent logos that are mostly dark (e.g. black lettering) would vanish on the dark tiles, so they are put on a
     * light rounded plate. Logos with their own background and light transparent logos stay as they are.
     */
    private fun needsLightPlate(src: Bitmap): Boolean {
        if (!src.hasAlpha()) return false
        val small = Bitmap.createScaledBitmap(src, 48, 48, true)
        var transparent = 0
        var opaque = 0
        var lum = 0.0
        for (y in 0 until 48) for (x in 0 until 48) {
            val px = small.getPixel(x, y)
            if (Color.alpha(px) < 128) transparent++
            else {
                opaque++
                lum += 0.114 * Color.blue(px) + 0.587 * Color.green(px) + 0.299 * Color.red(px)
            }
        }
        val transparentShare = transparent / (48.0 * 48.0)
        val avg = if (opaque > 0) lum / opaque else 255.0
        return transparentShare > 0.12 && avg < 110
    }

    /** A small logo for the search results list (same look as a stored logo, not saved), or null when the bytes are no image. */
    fun thumb(data: ByteArray, mode: LogoMode = LogoMode.FIT): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            if (bounds.outWidth < 16 || bounds.outHeight < 16) return null
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleFor(bounds.outWidth, bounds.outHeight, THUMB) }
            val src = BitmapFactory.decodeByteArray(data, 0, data.size, opts) ?: return null
            render(src, mode, THUMB)
        } catch (e: Exception) {
            null
        }
    }

    private fun store(id: String, src: Bitmap, mode: LogoMode) {
        val square = render(src, mode, SIZE)
        remove(id)
        File(dir, prefix(id) + System.currentTimeMillis() + ".png").outputStream().use {
            square.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun render(src: Bitmap, mode: LogoMode, size: Int): Bitmap {
        val SIZE = size
        val square = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(square)
        val plate = needsLightPlate(src)
        val inner = if (plate) SIZE * 0.84f else SIZE.toFloat()
        if (plate) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFEDEDED.toInt() }
            canvas.drawRoundRect(RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat()), SIZE * 0.16f, SIZE * 0.16f, paint)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val offset = (SIZE - inner) / 2f
        if (mode == LogoMode.FILL && !plate) {
            val scale = SIZE.toFloat() / minOf(src.width, src.height)
            val w = src.width * scale
            val h = src.height * scale
            canvas.drawBitmap(src, null, RectF((SIZE - w) / 2f, (SIZE - h) / 2f, (SIZE + w) / 2f, (SIZE + h) / 2f), paint)
        } else {
            val scale = inner / maxOf(src.width, src.height)
            val w = src.width * scale
            val h = src.height * scale
            canvas.drawBitmap(src, null, RectF(offset + (inner - w) / 2f, offset + (inner - h) / 2f, offset + (inner + w) / 2f, offset + (inner + h) / 2f), paint)
        }
        return square
    }

    fun has(id: String): Boolean = file(id) != null

    fun remove(id: String) {
        dir.listFiles()?.filter { it.name.startsWith(prefix(id)) }?.forEach { it.delete() }
    }

    companion object {
        const val SIZE = 256
        const val THUMB = 96
    }
}
