package tools.shout.mobile.utils.images

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.*
import androidx.core.graphics.scale


class ImageUtils(val context: Context) {

    private val contentResolver = context.contentResolver

    fun saveShoutPreparedImageLocally(filename: String, outputStream: OutputStream): Uri {

        val tempDir = File(context.cacheDir, ".temp_images").apply {
            if (!exists()) mkdirs()
        }

        val targetFile = File(tempDir, filename)

        FileOutputStream(targetFile).use { destinationStream ->
            if (outputStream is ByteArrayOutputStream) {
                outputStream.writeTo(destinationStream)
            } else {
                throw IllegalArgumentException("Unsupported OutputStream type. Expected ByteArrayOutputStream.")
            }
        }

        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            targetFile
        )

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
