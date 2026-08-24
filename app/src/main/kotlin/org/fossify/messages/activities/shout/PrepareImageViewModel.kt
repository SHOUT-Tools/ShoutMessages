package org.fossify.messages.activities.shout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
// TODO: What is the range we want for these slider values??


class PrepareImageViewModel: ViewModel() {
    private val _uiState = MutableStateFlow(PrepareImageUiState())
    val uiState: StateFlow<PrepareImageUiState> = _uiState.asStateFlow()

    lateinit var imageUtils: ImageUtils
    lateinit var transportEncodingUtils: TransportEncodingUtils
    lateinit var loggingUtils: LoggingUtils
    lateinit var sessionDb: ShoutSessionsDao

    var addressForEncoding: String? = null

    data class PrepareImageUiState(
        var isEditing: Boolean = false,
        var isModified: Boolean = false,
        var originalImageUri: Uri? =  null,
        var modifiedImageUri: Uri? = null,
        var quality: Int = 50,
        var scaleFactor: Float = 1.0f,
        var previewBitmap: Bitmap? = null,
        var numMessages: Int = 0,
        var textDescribingResolution: String? = null,
        var textColor: Int = 0,
        var isImageAcceptable: Boolean = false,
        var numCrunchingPasses: Int = 1
    )

    fun setup(context: Context, originalImage: Uri, name: String? = null) {
        imageUtils = context.imageUtils
        transportEncodingUtils = context.transportEncodingUtils
        sessionDb = context.sessionsDb

        _uiState.value.originalImageUri = originalImage
    }

    private fun setupPhoneNumber(phoneNumber: String) {
        viewModelScope.launch(Dispatchers.IO) {
            addressForEncoding = phoneNumber
        }
    }

    fun toggleEditMode() {
        _uiState.value = _uiState.value.copy(isEditing = false)
    }

    fun getOriginalImage(): Uri {
        require(_uiState.value.originalImageUri != null) { "Couldn't find original image to work from "}
        _uiState.value.originalImageUri?.also {
            return it
        }
        throw Exception("Could not get original image URI")
    }

    fun getModifiedImage(): String {
        return _uiState.value.originalImageUri.toString()
    }

    fun setSourceImage(imageUri: Uri?) {
        _uiState.update { currentState ->
            currentState.copy(
                originalImageUri = imageUri
            )
        }
        updatePreview()
    }

    fun setQuality(newQuality: Int) {
        _uiState.update { currentState ->
            currentState.copy(
                quality = newQuality
            )
        }
        updatePreview()
    }

    fun setScaleFactor(newScaleFactor: Float) {
        _uiState.update { currentState ->
            currentState.copy(
                scaleFactor = newScaleFactor
            )
        }
        updatePreview()
    }

    fun getIsImageValidForSending(): Boolean {
        return uiState.value.numMessages < Constants.MAX_MESSAGES &&
            uiState.value.originalImageUri != null
    }

    fun getImageResolutionText(): String {
        _uiState.value.also {
            it.previewBitmap?.also {
                return "${it.width} by ${it.height}"
            }
            return ""
        }
    }

    fun updatePreview() {
        _uiState.value.also {
            require (it.originalImageUri != null) { "Could not get original image URI "}

            val updatedPreviewBytesAndBitmap = imageUtils.getCompressedScaledBitmap(imageUri=it.originalImageUri, scaleFactor=_uiState.value.scaleFactor, quality=_uiState.value.quality)

            val newUri = imageUtils.saveShoutPreparedImageLocally(getNewWebPFilename(), updatedPreviewBytesAndBitmap.first)
            _uiState.value.modifiedImageUri = newUri

            val updatedResolutionText = getImageResolutionText()
            val isImageAcceptable = getIsImageValidForSending()

            _uiState.update { currentState ->
                currentState.copy(
                    previewBitmap = updatedPreviewBytesAndBitmap.second,
                    textDescribingResolution = updatedResolutionText,
                    isImageAcceptable = isImageAcceptable
                )
            }

            viewModelScope.launch {
                updateNumSmsMessages(updatedPreviewBytesAndBitmap.first)
            }
        }
    }

    fun getMessageCountTextColor(numMessages: Int): Int {
        val exceedsLimit = numMessages > Constants.MAX_MESSAGES
        val enoughForWarning = numMessages >= Constants.WARN_IF_THIS_MANY_MESSAGES
        if (exceedsLimit) return Color.RED
        else if (enoughForWarning) return Color.rgb(200, 100, 0)
        else return Color.BLACK
    }

    fun updateNumSmsMessages(stream: ByteArrayOutputStream) {
        val estimate = transportEncodingUtils.estimateNumTexts(stream.toByteArray())

        val textColor = getMessageCountTextColor(estimate)

        _uiState.update { currentState ->
            currentState.copy(
                numMessages = estimate,
                textColor = textColor
            )

        }
    }

    private fun getNewWebPFilename(): String {
        UUID.randomUUID().also {
            return "$it.webp"
        }
    }

    fun updateSizeAndImage(newValue: Float) {
        _uiState.value = _uiState.value.copy(
            scaleFactor = newValue,
            isModified = true
        )
        updatePreview()
    }

    fun updateQualityAndImage(newValue: Float) {
        _uiState.value = _uiState.value.copy(
            quality = newValue.toInt(),
            isModified = true
        )
        updatePreview()
    }


}
