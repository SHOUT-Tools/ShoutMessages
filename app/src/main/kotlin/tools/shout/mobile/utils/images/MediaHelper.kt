package tools.shout.mobile.utils.images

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
import org.fossify.messages.extensions.loggingUtils


class ImageUtils(val context: Context) {

    private val contentResolver = context.contentResolver

    fun saveShoutPreparedImageLocally(filename: String?, outputStream: OutputStream): Uri {

        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/webp")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
        }

        val imageUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            ?: throw IOError(IOException("Failed to create new MediaStore record."))

        contentResolver.openOutputStream(imageUri)?.use { destinationStream ->
            if (outputStream is ByteArrayOutputStream) {
                outputStream.writeTo(destinationStream)
            } else {
                throw IllegalArgumentException("Unsupported OutputStream type. Expected ByteArrayOutputStream to extract bytes.")
            }
        } ?: throw IOException("Failed to open output stream for URI: $imageUri")

        return imageUri
    }

    fun getScaledBitmap(imageUri: Uri?, scaleFactor: Float): Bitmap {
        if (imageUri == null) { throw Error("Needed an imageUri to get scaled bitmap but it was null.") }

        val source: ImageDecoder.Source = ImageDecoder.createSource(contentResolver, imageUri)
        var bitmap = ImageDecoder.decodeBitmap(source)

        if (scaleFactor < 1.0f) {
            bitmap = bitmap.scale((bitmap.getWidth() * scaleFactor).toInt(), (bitmap.getHeight() * scaleFactor).toInt())
        }
        return bitmap
    }

    fun getCompressedScaledBitmap(imageUri: Uri?, scaleFactor: Float, quality: Int, numPasses: Int = 1): Pair<ByteArrayOutputStream, Bitmap?> {
        val bmp = getScaledBitmap(imageUri, scaleFactor)
        val out = ByteArrayOutputStream()

        val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        }
        else {
            Bitmap.CompressFormat.WEBP
        }

        bmp.compress(format, quality, out)
        val byteArray = out.toByteArray()
        val previewBitmap = BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size)

        return Pair(out, previewBitmap)
    }
}
