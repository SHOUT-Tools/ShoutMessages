package org.gisa.shout.services.images

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.FileProvider
import org.gisa.shout.Constants
import java.io.*
import java.util.Objects

class ImageUtils(val context: Context) {

    @Throws(IOException::class)
    fun saveCompressedImageLocallySupportingA9(cx: Context, cr: ContentResolver, filename: String?, bitmap: Bitmap): Uri {
        val imageUri: Uri?
        val fos: OutputStream?
        val type = ".webp" // Or .jpg
        val filenameWithType = filename + type

        // Does not work in Android 9 but that's OK because we are developing for 12+
        val contentValues = ContentValues()
        contentValues.put(MediaStore.MediaColumns.DISPLAY_NAME, filenameWithType)
        contentValues.put(MediaStore.MediaColumns.MIME_TYPE, "image/webp")
        contentValues.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
        imageUri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
        fos = cr.openOutputStream(Objects.requireNonNull<Uri?>(imageUri))

        bitmap.compress(Bitmap.CompressFormat.WEBP, 100, fos!!)
        Objects.requireNonNull<OutputStream?>(fos).close()
        return imageUri!!
    }

    @Throws(IOException::class)
    fun getScaledBitmap(cr: ContentResolver?, imageUri: Uri?, scaleFactor: Float): Bitmap {
        var bitmap = MediaStore.Images.Media.getBitmap(cr, imageUri)
        if (scaleFactor < 1.0f) {
            // Downsize bitmap
            bitmap = Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.getWidth() * scaleFactor).toInt(),
                (bitmap.getHeight() * scaleFactor).toInt(), true
            )
        }
        return bitmap
    }

    @Throws(IOException::class)
    fun getCompressedScaledBitmap(cr: ContentResolver?, imageUri: Uri?, scaleFactor: Float, quality: Int): Bitmap? {
        val bmp = getScaledBitmap(cr, imageUri, scaleFactor)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return BitmapFactory.decodeStream(ByteArrayInputStream(out.toByteArray()))
    }
}
