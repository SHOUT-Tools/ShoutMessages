package tools.shout.mobile.utils.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.*
import androidx.core.graphics.scale
import kotlin.math.roundToInt


class ImageUtils(val context: Context) {

    private val contentResolver = context.contentResolver
    private val qualityFactor = 0.25
    private val maxPixelWidthForSD = 600
    private val sdBitmapCompression = 75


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
        val bitmap = ImageDecoder.decodeBitmap(source)

        if (scaleFactor < 1.0f) {
            var scaledBitmap: Bitmap? = null
            try {
                scaledBitmap = bitmap.scale(
                    (bitmap.width * scaleFactor).toInt().coerceAtLeast(1),
                    (bitmap.height * scaleFactor).toInt().coerceAtLeast(1)
                )
            } finally {
                if (scaledBitmap !== bitmap) {
                    bitmap.recycle()
                }
            }
            return requireNotNull(scaledBitmap)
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

        try {
            bitmap.compress(format, (quality.toFloat() * qualityFactor).toInt(), outputStream)

            val byteArray = outputStream.toByteArray()
            val previewBitmap = BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size)

            return ImageProcessingResult(outputStream, previewBitmap)
        } finally {
            bitmap.recycle()
        }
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

    fun downsampleIfHD(uri: Uri, context: Context): Uri? {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        val width = options.outWidth
        if (width > maxPixelWidthForSD) {
            val sdBitmap = rescaleToWidth(uri, maxPixelWidthForSD)

            val tempDir = File(context.filesDir, "images").apply {
                if (!exists()) mkdirs()
            }

            val imageFile = File(tempDir, "temp_image_${System.currentTimeMillis()}.webp")

            try {
                imageFile.outputStream().use { stream ->
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    sdBitmap.compress(format, sdBitmapCompression, stream)
                }
            } finally {
                sdBitmap.recycle()
            }

            // Use Uri.fromFile for internal use, or FileProvider for external intents
            return Uri.fromFile(imageFile)
        }
        return uri
    }


    data class ImageProcessingResult(val outputStream: ByteArrayOutputStream, val bitmap: Bitmap?)
}
