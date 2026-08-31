package org.fossify.messages.activities.shout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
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
import org.fossify.messages.interfaces.ShoutSessionsDao
import tools.shout.mobile.Constants
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.images.ImageUtils
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.also


// TODO: Reset if we return to the initial values

class PrepareImageViewModel: ViewModel() {
    private val _uiState = MutableStateFlow(PrepareImageUiState())
    val uiState: StateFlow<PrepareImageUiState> = _uiState.asStateFlow()

    val maxPixelWidthForSD = 1024

    lateinit var imageUtils: ImageUtils
    lateinit var transportEncodingUtils: TransportEncodingUtils
    lateinit var loggingUtils: LoggingUtils
    lateinit var sessionDb: ShoutSessionsDao

    private var imageFilename: String? = null

    var title: String? = null

    private var imageProcessingJob: Job? = null

    data class PrepareImageUiState(
        var isEditing: Boolean = false,
        var isModified: Boolean = false,
        var originalImageUri: Uri? =  null,
        var modifiedImageUri: Uri? = null,
        var quality: Int = 50,
        var scaleFactor: Float = 1.0f,
        var numMessages: Int = 0,
        var textColor: Int = 0,
        var isImageAcceptable: Boolean = false,
        var numCrunchingPasses: Int = 1,
        var previewBitmap: Bitmap? = null
    )

    fun setup(context: Context, originalImage: Uri, name: String? = null) {
        imageUtils = context.imageUtils
        transportEncodingUtils = context.transportEncodingUtils
        sessionDb = context.sessionsDb
        title = name

        val sourceImage = downsampleIfHD(originalImage)

        _uiState.update {
            it.copy(
                originalImageUri = originalImage
            )
        }
    }

    private fun downsampleIfHD(uri: Uri) {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(uri.toString(), options)
        val width = options.outWidth
        if (width > maxPixelWidthForSD) {
            val sdBitmap = imageUtils.rescaleToWidth(uri, maxPixelWidthForSD)
            val newUri = imageUtils.saveBitmapToWebP(sdBitmap)
            _uiState.update {
                it.copy(
                    originalImageUri = sdUri
                )
            }
        }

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
                require (it.originalImageUri != null) { "Could not get original image URI "}

                val updatedPreviewBytesAndBitmap = imageUtils.getCompressedScaledBitmap(imageUri=it.originalImageUri, scaleFactor=_uiState.value.scaleFactor, quality=_uiState.value.quality)
                val newUri = imageUtils
                    .saveShoutPreparedImageLocally(getFilename(), updatedPreviewBytesAndBitmap.outputStream)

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
        if (uiState.value.isModified) {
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
    }


    fun updateSizeAndImage(newValue: Float) {
        _uiState.update {
            it.copy(
                scaleFactor = newValue,
                isModified = true
            )
        }

        viewModelScope.launch(Dispatchers.IO) {
            updatePreview()
        }

    }

    fun updateQualityAndImage(newValue: Float) {
        _uiState.update {
            it.copy(
                quality = newValue.toInt(),
                isModified = true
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
        imageFilename = imageUtils.getNewWebPFilename()
        return imageFilename!!
    }

}
