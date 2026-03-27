package org.fossify.messages.activities.shout

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.fossify.commons.extensions.getByteArray
import org.fossify.messages.extensions.imageUtils
import org.gisa.shout.Constants
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.images.ImageUtils
import java.text.MessageFormat

data class PrepareImageUiState(
    var imageUri: Uri? = null,
    var quality: Int = 50,
    var scaleFactor: Float = 1.0f,
    var previewBitmap: Bitmap? = null,
    var numMessages: Int = 0,
    var resolutionText: String? = null,
    var messageColor: Int = 0
)



class PrepareImageViewModel: ViewModel() {
    private val _uiState = MutableStateFlow(PrepareImageUiState())
    val uiState: StateFlow<PrepareImageUiState> = _uiState.asStateFlow()
    lateinit var imageUtils: ImageUtils

    fun setup(context: Context) {
        imageUtils = context.imageUtils
    }

    fun setSourceImage(imageUri: Uri?) {
        _uiState.update { currentState ->
            currentState.copy(
                imageUri = imageUri
            )
            updatePreview()
        }
    }

    fun clearImage() {
        _uiState.update { currentState ->
            currentState.copy(
                imageUri = null
            )
            updatePreview()
        }
    }

    fun setQuality(newQuality: Int) {
        _uiState.update { currentState ->
            currentState.copy(
                quality = newQuality
            )
            updatePreview()
        }
    }

    fun setScaleFactor(newScaleFactor: Float) {
        _uiState.update { currentState ->
            currentState.copy(
                scaleFactor = newScaleFactor
            )
            updatePreview()
        }
    }

    fun setBmpPreview(newBitmap: Bitmap?) {
        _uiState.update { currentState ->
            currentState.copy(
                previewBitmap = newBitmap
            )
        }
    }

    fun setNumMessages(newNumMessages: Int) {
        _uiState.update { currentState ->
            currentState.copy(
                numMessages = newNumMessages
            )
        }
    }

    fun canSelectImage(): Boolean {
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
            val numSMSMessagesRequired = getNumSMSMessages()

            _uiState.update { currentState ->
                currentState.copy(
                    previewBitmap = updatedPreviewImage,
                    resolutionText = updatedResolutionText,
                    messageColor = getMessageCountTextColor(numSMSMessagesRequired),
                    numMessages = numSMSMessagesRequired
                )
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

    fun getNumSMSMessages(): Int {
//        viewModel.imageUri?.also {
//        try {
//            binding.tvMessageCount.apply {
//                val bytes = getBytesForImage() ?: return
//                val sendableShoutTexts = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, getSessionId())
//                viewModel.numMessages = sendableShoutTexts.count()
//                val shouldWarnOfTooManyMessages = viewModel.numMessages > Constants.WARN_IF_THIS_MANY_MESSAGES
//                val overPasteLimit = viewModel.numMessages > Constants.PASTE_MESSAGE_LIMIT
//                val messagesText = MessageFormat.format("Approximately {0} messages required", viewModel.numMessages)
//                binding.tvMessageCount.apply {
//                    text = messagesText
//                }
//
//                return
//            }
//        } catch (e: Exception) {
//            Log.e(Constants.TAG, "Problem updating message count!")
//            throw e
//        }
    }

    fun getBytesForImage(): ByteArray? {
        return imageUtils.getCompressedScaledBitmap(viewModel.imageUri, viewModel.scaleFactor, viewModel.quality)?.getByteArray()
    }

}
