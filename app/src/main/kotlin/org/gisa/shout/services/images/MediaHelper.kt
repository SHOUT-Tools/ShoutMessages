package org.gisa.shout.services.images

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.*
import java.util.Objects
import androidx.core.graphics.scale


class ImageUtils(val context: Context) {

    private val contentResolver = context.contentResolver

    // TODO: Understand what this is
    fun saveCompressedImageLocallySupportingA9(filename: String?, bitmap: Bitmap): Uri {
        val imageUri: Uri?
        val fos: OutputStream?
        val type = ".webp" // Or .jpg
        val filenameWithType = filename + type

        // Does not work in Android 9 but that's OK because we are developing for 12+
        val contentValues = ContentValues()
        contentValues.put(MediaStore.MediaColumns.DISPLAY_NAME, filenameWithType)
        contentValues.put(MediaStore.MediaColumns.MIME_TYPE, "image/webp")
        contentValues.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)

        imageUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

        fos = contentResolver.openOutputStream(Objects.requireNonNull<Uri?>(imageUri))

        bitmap.compress(Bitmap.CompressFormat.WEBP, 100, fos!!)
        Objects.requireNonNull<OutputStream?>(fos).close()
        return imageUri!!
    }

    fun getScaledBitmap(imageUri: Uri?, scaleFactor: Float): Bitmap {
        if (imageUri == null) { throw Error("Needed an imageUri to get scaled bitmap but it was null.") }

        val source: ImageDecoder.Source = ImageDecoder.createSource(contentResolver, imageUri)
        var bitmap = ImageDecoder.decodeBitmap(source)

        if (scaleFactor < 1.0f) {
            // Downsize bitmap
            bitmap = bitmap.scale((bitmap.getWidth() * scaleFactor).toInt(), (bitmap.getHeight() * scaleFactor).toInt())
        }
        return bitmap
    }

    fun getCompressedScaledBitmap(imageUri: Uri?, scaleFactor: Float, quality: Int): Bitmap? {
        val bmp = getScaledBitmap(imageUri, scaleFactor)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return BitmapFactory.decodeStream(ByteArrayInputStream(out.toByteArray()))
    }
}
