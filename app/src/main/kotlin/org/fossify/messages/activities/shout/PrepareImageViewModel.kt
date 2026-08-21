package org.fossify.messages.activities.shout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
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
import com.bumptech.glide.Glide

data class PrepareImageUiState(
    var isEditing: Boolean = false,
    var isModified: Boolean = false,
    var originalImageUri: Uri? = null,
    var modifiedImageUri: Uri? = null,
    var quality: Int = 50,
    var scaleFactor: Float = 1.0f,
    var previewBitmap: Bitmap? = null,
    var numMessages: Int = 0,
    var textResolution: String? = null,
    var textColor: Int = 0,
    var isImageAcceptable: Boolean = false,
    var numCrunchingPasses: Int = 1
)


class PrepareImageViewModel: ViewModel() {
    private val _uiState = MutableStateFlow(PrepareImageUiState())
    val uiState: StateFlow<PrepareImageUiState> = _uiState.asStateFlow()

    lateinit var imageUtils: ImageUtils
    lateinit var transportEncodingUtils: TransportEncodingUtils
    lateinit var loggingUtils: LoggingUtils
    lateinit var sessionDb: ShoutSessionsDao

    var addressForEncoding: String? = null

    fun setup(context: Context, phoneNumber: String, name: String? = null) {
        imageUtils = context.imageUtils
        transportEncodingUtils = context.transportEncodingUtils
        sessionDb = context.sessionsDb
        setupPhoneNumber(phoneNumber)
    }

    private fun setupPhoneNumber(phoneNumber: String) {
        viewModelScope.launch(Dispatchers.IO) {
            addressForEncoding = phoneNumber
        }
    }

    fun toggleEditMode() {
        _uiState.value = _uiState.value.copy(isEditing = false)
    }

    fun getOriginalImage(): String {
        require(_uiState.value.originalImageUri != null) { "Couldn't find original image to work from "}
        return _uiState.value.originalImageUri.toString()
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
            if (it.originalImageUri == null) { return }

            val updatedPreviewBytesAndBitmap = imageUtils.getCompressedScaledBitmap(imageUri=it.originalImageUri, scaleFactor=_uiState.value.scaleFactor, quality=_uiState.value.quality)

            val newUri = imageUtils.saveShoutPreparedImageLocally(getNewWebPFilename(), updatedPreviewBytesAndBitmap.first)
            _uiState.value.modifiedImageUri = newUri

            val updatedResolutionText = getImageResolutionText()
            val isImageAcceptable = getIsImageValidForSending()

            _uiState.update { currentState ->
                currentState.copy(
                    previewBitmap = updatedPreviewBytesAndBitmap.second,
                    textResolution = updatedResolutionText,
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

}
