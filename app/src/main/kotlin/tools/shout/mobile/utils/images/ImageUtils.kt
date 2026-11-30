package tools.shout.mobile.utils.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.*
import androidx.core.graphics.scale
import kotlin.math.roundToInt


class ImageUtils(val context: Context) {

    private val contentResolver = context.contentResolver
    private val qualityFactor = 0.25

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

        bitmap.compress(format, (quality.toFloat() * qualityFactor).toInt(), outputStream)

        val byteArray = outputStream.toByteArray()
        val previewBitmap = BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size)

        return ImageProcessingResult(outputStream, previewBitmap)
    }

    fun rescaleToWidth(imageUri: Uri, newWidth: Int): Bitmap {
        val source = ImageDecoder.createSource(this.contentResolver, imageUri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val originalWidth = info.size.width
            val originalHeight = info.size.height
            val aspectRatio = originalWidth.toFloat() / originalHeight.toFloat()
            val newHeight = (newWidth / aspectRatio).roundToInt()

            decoder.setTargetSize(newWidth, newHeight)
            decoder.isMutableRequired = true
        }
    }

    data class ImageProcessingResult(val outputStream: ByteArrayOutputStream, val bitmap: Bitmap?)
}
