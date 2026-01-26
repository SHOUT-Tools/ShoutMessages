package org.gisa.shout.services.images

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.*
import androidx.core.graphics.scale


class ImageUtils(val context: Context) {

    private val contentResolver = context.contentResolver

    // TODO: Make sure the image is actually small on disk.
    fun saveCompressedImageLocally(filename: String?, bitmap: Bitmap): Uri {
        try {
            val imageUri: Uri?
            val stream: OutputStream?
            val type = ".jpg" // Or .jpg
            val filenameWithType = filename + type

            val contentValues = ContentValues()
            contentValues.put(MediaStore.MediaColumns.DISPLAY_NAME, filenameWithType)
            contentValues.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpg")
            contentValues.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)

            imageUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues) ?: throw Exception("Could not get imageUri")

            stream = contentResolver.openOutputStream(imageUri)

            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, stream!!)

            stream.close()

            return imageUri
        }
        catch(e: Exception) {
            throw e
        }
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
