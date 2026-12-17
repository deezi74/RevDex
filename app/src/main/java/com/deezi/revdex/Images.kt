package com.deezi.revdex

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

object Images {
    fun scaled(b: Bitmap, maxSide: Int): Bitmap {
        val m = max(b.width, b.height)
        if (m <= maxSide) return b
        val f = maxSide.toFloat() / m
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt(), (b.height * f).toInt(), true)
    }

    fun jpeg(b: Bitmap, maxSide: Int = 1024, quality: Int = 80): ByteArray =
        ByteArrayOutputStream().also { scaled(b, maxSide).compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()

    fun save(dir: File, b: Bitmap): String {
        val f = File(dir, "car_${System.currentTimeMillis()}.jpg")
        f.outputStream().use { scaled(b, 1600).compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return f.absolutePath
    }

    /** Copies a picked gallery image into app storage. */
    fun importUri(context: Context, uri: Uri, dir: File): String? = runCatching {
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        save(dir, bmp)
    }.getOrNull()
}

/** Hands a scan or VIN result to the add-car form. */
object Prefill {
    var draft: com.deezi.revdex.data.Vehicle? = null
    var photo: Bitmap? = null
    var miles: Int? = null
    fun take(): Triple<com.deezi.revdex.data.Vehicle?, Bitmap?, Int?> = Triple(draft, photo, miles).also { draft = null; photo = null; miles = null }
}
