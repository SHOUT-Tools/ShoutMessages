package org.fossify.messages.activities.shout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.imageUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.SessionsDao
import tools.shout.mobile.Constants
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.images.ImageUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.also


class PrepareImageViewModel: ViewModel() {
    private val _uiState = MutableStateFlow(PreparableImageUiState())
    val uiState: StateFlow<PreparableImageUiState> = _uiState.asStateFlow()

    val maxPixelWidthForSD = 600
    val sdBitmapCompression = 75

    lateinit var imageUtils: ImageUtils
    lateinit var transportEncodingUtils: TransportEncodingUtils
    lateinit var loggingUtils: LoggingUtils
    lateinit var sessionDb: SessionsDao

    private var imageFilename: String? = null

    var title: String? = null

    private var imageProcessingJob: Job? = null

    private var _initialSizeValue: Float? = null

    private var _initialQualityValue: Float? = null

    data class PreparableImageUiState(
        var isEditing: Boolean = true,
        var isModified: Boolean = false,
        var baseImageUri: Uri? =  null,
        var modifiedImageUri: Uri? = null,
        var quality: Int = 100,
        var scaleFactor: Float = 1.0f,
        var numMessages: Int? = null,
        var textColor: Int = 0,
        var isImageAcceptable: Boolean = false,
        var numCrunchingPasses: Int = 1,
        var previewBitmap: Bitmap? = null
    )

    fun setup(context: Context, originalImage: Uri, name: String? = null, initialSizeValue: Float, initialQualityValue: Float) {
        imageUtils = context.imageUtils
        transportEncodingUtils = context.transportEncodingUtils
        sessionDb = context.sessionsDb
        title = name

        _initialQualityValue = initialQualityValue
        _initialSizeValue = initialSizeValue

        viewModelScope.launch(Dispatchers.IO) {
            val uriAssuringDownsample = downsampleIfHD(originalImage, context)
            _uiState.update {
                it.copy(
                    baseImageUri = uriAssuringDownsample
                )
            }
            updatePreview()
        }
    }

    private fun downsampleIfHD(uri: Uri, context: Context): Uri? {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        val width = options.outWidth
        if (width > maxPixelWidthForSD) {
            val sdBitmap = imageUtils.rescaleToWidth(uri, maxPixelWidthForSD)

            val tempDir = File(context.filesDir, "images").apply {
                if (!exists()) mkdirs()
            }

            val imageFile = File(tempDir, "temp_image_${System.currentTimeMillis()}.webp")

            imageFile.outputStream().use { stream ->
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                sdBitmap.compress(format, sdBitmapCompression, stream)
            }

            sdBitmap.recycle()

            // Use Uri.fromFile for internal use, or FileProvider for external intents
            return Uri.fromFile(imageFile)
        }
        return uri
    }


    fun toggleEditMode() {
        _uiState.update {
            it.copy(
                isEditing = !_uiState.value.isEditing
            )
        }

    }

    fun getIsImageValidForSending(): Boolean {
        return uiState.value.isImageAcceptable
    }

    suspend fun updatePreviewDebounced() {
        imageProcessingJob?.cancel()
        imageProcessingJob = viewModelScope.launch(Dispatchers.IO) {
            updatePreview()
        }
    }

    suspend fun updatePreview() {
        try {
            _uiState.value.also {
                require (it.baseImageUri != null) { "Could not get original image URI "}

                val updatedPreviewBytesAndBitmap = imageUtils.getCompressedScaledBitmap(imageUri=it.baseImageUri, scaleFactor=_uiState.value.scaleFactor, quality=_uiState.value.quality)
                val newUri = imageUtils
                    .saveShoutPreparedImageLocally(getNewWebPFilename(), updatedPreviewBytesAndBitmap.outputStream)

                withContext(Dispatchers.Main) {
                    updateUIStateWithNewModifiedImage(newUri, updatedPreviewBytesAndBitmap.bitmap, updatedPreviewBytesAndBitmap.outputStream)
                }
            }
        }
        catch(e: Exception) {
            loggingUtils.secureLog(e.message ?: "Error preparing preview image")
        }
    }

    fun getMessageCountTextColor(isAcceptable: Boolean): Int {
        return if (isAcceptable) {
            Color.BLACK
        }
        else {
            Color.RED
        }
    }

    fun updateUIStateWithNewModifiedImage(newUri: Uri, newBitmap: Bitmap?, stream: ByteArrayOutputStream) {
        val estimatedNumMessages = transportEncodingUtils.estimateNumTexts(stream.toByteArray())
        val isAcceptable = estimatedNumMessages <= Constants.MAX_NUM_MESSAGES_FOR_IMAGE
        val textColor = getMessageCountTextColor(isAcceptable)

        _uiState.update { currentState ->
            currentState.copy(
                modifiedImageUri = newUri,
                numMessages = estimatedNumMessages,
                textColor = textColor,
                isImageAcceptable = isAcceptable,
                previewBitmap = newBitmap
            )
        }
    }


    fun updateSizeAndImage(newValue: Float) {
        val hasBeenModified = (newValue != _initialSizeValue) || (uiState.value.quality.toFloat() != _initialQualityValue)

        _uiState.update {
            it.copy(
                scaleFactor = newValue,
                isModified = hasBeenModified,
                numMessages = null
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            updatePreview()
        }
    }

    fun updateQualityAndImage(newValue: Float) {
        val hasBeenModified = (newValue != _initialQualityValue) || (uiState.value.scaleFactor != _initialSizeValue)

        _uiState.update {
            it.copy(
                quality = newValue.toInt(),
                isModified = hasBeenModified,
                numMessages = null
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            updatePreview()
        }
    }



    fun getFilename(): String {
        imageFilename?.also {
            return it
        }
        imageFilename = getNewWebPFilename()
        return imageFilename!!
    }



    private fun getNewWebPFilename(): String {
        UUID.randomUUID().also {
            return "$it.webp"
        }
    }


}
