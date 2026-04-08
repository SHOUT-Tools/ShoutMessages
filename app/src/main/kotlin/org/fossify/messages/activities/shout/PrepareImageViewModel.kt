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
import org.fossify.commons.extensions.getByteArray
import org.fossify.messages.extensions.imageUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.ShoutSessionsDao
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.images.ImageUtils

data class PrepareImageUiState(
    var originalImageUri: Uri? = null,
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
    lateinit var sessionDb: ShoutSessionsDao

    var sessionIdForEncoding: ShoutSessionId? = null

    fun setup(context: Context, phoneNumber: String) {
        imageUtils = context.imageUtils
        transportEncodingUtils = context.transportEncodingUtils
        sessionDb = context.sessionsDb
        setupSessionId(phoneNumber)
    }

    private fun setupSessionId(phoneNumber: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val session = sessionDb.getShoutSessionWithPhoneNumber(phoneNumber)
            require(session != null) { "Couldn't find session for phone number $phoneNumber" }
            sessionIdForEncoding = session.id
        }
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

    // TODO: Include after update
    fun getIsImageSelectable(): Boolean {
        return uiState.value.numMessages < Constants.MAX_MESSAGES &&
            uiState.value.originalImageUri != null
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
        _uiState.value.originalImageUri?.also {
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
        require (sessionIdForEncoding != null) { throw Error("No session ID available for calculating number of SMS messages") }

        val bytes = getBytesForEstimate() ?: throw Error("Could not get bytes for estimate")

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
            return imageUtils.getCompressedScaledBitmap(it.originalImageUri, it.scaleFactor, it.quality)?.getByteArray()
        }

    }

}
