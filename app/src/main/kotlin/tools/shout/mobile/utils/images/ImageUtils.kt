package tools.shout.mobile.utils.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.*
import androidx.core.graphics.scale
import java.util.UUID
import kotlin.math.roundToInt


class ImageUtils(val context: Context) {

    private val contentResolver = context.contentResolver

    fun saveShoutPreparedImageLocally(filename: String, outputStream: OutputStream): Uri {
        val tempDir = File(context.filesDir, "images").apply {
            if (!exists()) mkdirs()
        }

        val file = File(tempDir, filename)

        FileOutputStream(file).use { destinationStream ->
            if (outputStream is ByteArrayOutputStream) {
                outputStream.writeTo(destinationStream)
            } else {
                throw IllegalArgumentException("Unsupported OutputStream type. Expected ByteArrayOutputStream.")
            }
        }

        return Uri.fromFile(file)
    }

    fun getScaledBitmap(imageUri: Uri?, scaleFactor: Float): Bitmap {
        if (imageUri == null) { throw Exception("Needed an imageUri to get scaled bitmap but it was null.") }

        val source: ImageDecoder.Source = ImageDecoder.createSource(contentResolver, imageUri)
        var bitmap = ImageDecoder.decodeBitmap(source)

        if (scaleFactor < 1.0f) {
            bitmap = bitmap.scale((bitmap.getWidth() * scaleFactor).toInt(), (bitmap.getHeight() * scaleFactor).toInt())
        }
        return bitmap
    }

    fun getCompressedScaledBitmap(imageUri: Uri?, scaleFactor: Float, quality: Int): ImageProcessingResult {
        val bitmap = getScaledBitmap(imageUri, scaleFactor)
        val outputStream = ByteArrayOutputStream()

        val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        }
        else {
            Bitmap.CompressFormat.WEBP
        }

        bitmap.compress(format, quality, outputStream)

        val byteArray = outputStream.toByteArray()
        val previewBitmap = BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size)

        return ImageProcessingResult(outputStream, previewBitmap)
    }

    fun rescaleToWidth(imageUri: Uri, newWidth: Int): Bitmap {
        val source: ImageDecoder.Source = ImageDecoder.createSource(contentResolver, imageUri)
        val oldBitmap = ImageDecoder.decodeBitmap(source)
        val aspectRatio:Float = oldBitmap.width.toFloat() / oldBitmap.height.toFloat()
        val newHeight = (newWidth / aspectRatio).roundToInt()
        return oldBitmap.scale(newWidth, newHeight, false)
    }

    fun saveBitmapToWebP(bitmap: Bitmap): Uri {
        val outputStream = ByteArrayOutputStream()
        val format = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        }
        else {
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, 100, outputStream)
        val newFilename = getNewWebPFilename()
        return saveShoutPreparedImageLocally(newFilename, outputStream)
    }

    fun getNewWebPFilename(): String {
        UUID.randomUUID().also {
            return "$it.webp"
        }
    }

    data class ImageProcessingResult(val outputStream: ByteArrayOutputStream, val bitmap: Bitmap?)
}
