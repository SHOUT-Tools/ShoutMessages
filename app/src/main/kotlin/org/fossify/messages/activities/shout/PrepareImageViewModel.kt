package org.fossify.messages.activities.shout

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.gisa.shout.Constants

data class PrepareImageUiState(
    var imageUri: Uri? = null,
    var quality: Int = 50,
    var scaleFactor: Float = 1.0f,
    var bmpImagePreview: Bitmap? = null,
    var numMessages: Int = 0
)



class PrepareImageViewModel: ViewModel() {
    private val _uiState = MutableStateFlow(PrepareImageUiState())
    val uiState: StateFlow<PrepareImageUiState> = _uiState.asStateFlow()

    fun getImage(): Uri? {
        return uiState.value.imageUri
    }

    fun setSourceImage(imageUri: Uri?) {
        _uiState.update { currentState ->
            currentState.copy(
                imageUri = imageUri
            )
        }
    }

    fun clearImage() {
        _uiState.update { currentState ->
            currentState.copy(
                imageUri = null
            )
        }
    }

    fun setQuality(newQuality: Int) {
        _uiState.update { currentState ->
            currentState.copy(
                quality = newQuality
            )
        }
    }

    fun setScaleFactor(newScaleFactor: Float) {
        _uiState.update { currentState ->
            currentState.copy(
                scaleFactor = newScaleFactor
            )
        }
    }

    fun setBmpPreview(newBitmap: Bitmap?) {
        _uiState.update { currentState ->
            currentState.copy(
                bmpImagePreview = newBitmap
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
            it.bmpImagePreview?.also {
                return "${it.width} by ${it.height}"
            }
            return "?"
        }
    }

}
