package org.fossify.messages.activities.shout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.getByteArray
import org.fossify.messages.extensions.imageUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.images.ImageUtils

data class PrepareImageUiState(
    var imageUri: Uri? = null,
    var quality: Int = 50,
    var scaleFactor: Float = 1.0f,
    var previewBitmap: Bitmap? = null,
    var numMessages: Int = 0,
    var textResolution: String? = null,
    var textColor: Int = 0,
    var isImageAcceptable: Boolean = false
)


class PrepareImageViewModel: ViewModel() {
    private val _uiState = MutableStateFlow(PrepareImageUiState())
    val uiState: StateFlow<PrepareImageUiState> = _uiState.asStateFlow()
    lateinit var imageUtils: ImageUtils
    lateinit var transportEncodingUtils: TransportEncodingUtils

    var sessionIdForEncoding: ShoutSessionId? = null

    fun setup(context: Context, sessionId: ShoutSessionId) {
        imageUtils = context.imageUtils
        transportEncodingUtils = context.transportEncodingUtils

        sessionIdForEncoding = sessionId
    }

    fun setSourceImage(imageUri: Uri?) {
        _uiState.update { currentState ->
            currentState.copy(
                imageUri = imageUri
            )
        }
        updatePreview()
    }

    fun clearImage() {
        _uiState.update { currentState ->
            currentState.copy(
                imageUri = null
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

    // TODO: Include after update
    fun getIsImageSelectable(): Boolean {
        return uiState.value.numMessages < Constants.MAX_MESSAGES &&
            uiState.value.imageUri != null
    }

    fun getImageResolutionText(): String {
        _uiState.value.also {
            it.previewBitmap?.also {
                return "${it.width} by ${it.height}"
            }
            return "?"
        }
    }

    fun updatePreview() {
        _uiState.value.imageUri?.also {
            val updatedPreviewImage = imageUtils.getCompressedScaledBitmap(it, _uiState.value.scaleFactor, _uiState.value.quality)
            val updatedResolutionText = getImageResolutionText()
            val isImageAcceptable = getIsImageSelectable()

            _uiState.update { currentState ->
                currentState.copy(
                    previewBitmap = updatedPreviewImage,
                    textResolution = updatedResolutionText,
                    isImageAcceptable = isImageAcceptable
                )
            }

            viewModelScope.launch {
                updateNumSmsMessages()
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

    suspend fun updateNumSmsMessages() {
        if (sessionIdForEncoding != null) { return }

        val bytes = getBytesForEstimate() ?: throw Exception("Could not get bytes for estimate")
        val texts = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, sessionIdForEncoding!!)
        val textColor = getMessageCountTextColor(texts.count())

        _uiState.update { currentState ->
            currentState.copy(
                numMessages = texts.count(),
                textColor = textColor
            )

        }
    }

    fun getBytesForEstimate(): ByteArray? {
        _uiState.value.also {
            return imageUtils.getCompressedScaledBitmap(it.imageUri, it.scaleFactor, it.quality)?.getByteArray()
        }

    }

}
