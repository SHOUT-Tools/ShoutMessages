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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.messages.extensions.imageUtils
import org.fossify.messages.extensions.loggingUtils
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

    lateinit var imageUtils: ImageUtils
    lateinit var transportEncodingUtils: TransportEncodingUtils
    lateinit var loggingUtils: LoggingUtils
    lateinit var sessionDb: SessionsDao

    private var imageFilename: String? = null

    var title: String? = null

    private var imageProcessingJob: Job? = null

    private var _initialSizeValue: Float? = null

    private var _initialQualityValue: Float? = null

    private val qualityDecrementValue = 5
    private val maximumScaleFactor = 1.0f
    private val minimumScaleFactor = 0.1f
    private val scaleFactorDecrementValue = 0.1f
    private val maximumSizeReductionAttempts =
        ((maximumScaleFactor - minimumScaleFactor) / scaleFactorDecrementValue).toInt()

    data class PreparableImageUiState(
        var isLoading: Boolean = true,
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
        loggingUtils = context.loggingUtils
        sessionDb = context.sessionsDb
        title = name

        _initialQualityValue = initialQualityValue
        _initialSizeValue = initialSizeValue

        viewModelScope.launch(Dispatchers.IO) {
            var result: ImageUtils.ImageProcessingResult? = null
            var resultBitmapTransferred = false
            try {
                val uriAssuringDownsample = imageUtils.downsampleIfHD(originalImage, context)
                val startingQuality = initialQualityValue.toInt().coerceIn(1, 100)
                _uiState.update {
                    it.copy(
                        baseImageUri = uriAssuringDownsample,
                        scaleFactor = initialSizeValue,
                        quality = startingQuality
                    )
                }

                val startingSize = initialSizeValue.coerceIn(minimumScaleFactor, maximumScaleFactor)
                var quality = startingQuality
                var scaleFactor = startingSize
                search@ for (sizeAttempt in 0..maximumSizeReductionAttempts) {
                    scaleFactor = (startingSize - sizeAttempt * scaleFactorDecrementValue)
                        .coerceAtLeast(minimumScaleFactor)
                    val maximumQualityAttempts = if (sizeAttempt == 0) {
                        (startingQuality - 1 + qualityDecrementValue - 1) / qualityDecrementValue + 1
                    } else {
                        1
                    }
                    for (qualityAttempt in 0 until maximumQualityAttempts) {
                        val attemptQuality = if (sizeAttempt == 0) {
                            (startingQuality - qualityAttempt * qualityDecrementValue).coerceAtLeast(1)
                        } else {
                            1
                        }
                        quality = attemptQuality
                        val baseImageUri = requireNotNull(_uiState.value.baseImageUri) {
                            "Could not get original image URI"
                        }
                        val candidate = imageUtils.getCompressedScaledBitmap(
                            imageUri = baseImageUri,
                            scaleFactor = scaleFactor,
                            quality = attemptQuality
                        )
                        val previousResult = result
                        result = candidate
                        previousResult?.bitmap
                            ?.takeUnless { it === candidate.bitmap || it.isRecycled }
                            ?.recycle()
                        val estimatedNumMessages = transportEncodingUtils.estimateNumTexts(
                            candidate.outputStream.toByteArray()
                        )
                        if (estimatedNumMessages <= Constants.MAX_NUM_MESSAGES_FOR_IMAGE) {
                            break@search
                        }

                        if (attemptQuality > 1 || sizeAttempt < maximumSizeReductionAttempts) {
                            _uiState.update {
                                it.copy(numCrunchingPasses = it.numCrunchingPasses + 1)
                            }
                        }
                    }

                    if (scaleFactor == minimumScaleFactor) {
                        break
                    }
                }

                _uiState.update {
                    it.copy(
                        quality = quality,
                        scaleFactor = scaleFactor
                    )
                }

                val preparedResult = requireNotNull(result)
                val newUri = imageUtils.saveShoutPreparedImageLocally(
                    getNewWebPFilename(),
                    preparedResult.outputStream
                )
                withContext(Dispatchers.Main) {
                    updateUIStateWithNewModifiedImage(
                        newUri,
                        preparedResult.bitmap,
                        preparedResult.outputStream,
                        isModified = quality.toFloat() != _initialQualityValue
                            || scaleFactor != _initialSizeValue
                    )
                    resultBitmapTransferred = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loggingUtils.secureLog(e.message ?: "Error preparing preview image")
                _uiState.update { it.copy(isLoading = false) }
            } finally {
                if (!resultBitmapTransferred) {
                    result?.bitmap?.takeUnless { it.isRecycled }?.recycle()
                }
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

    fun markImageProcessing() {
        imageProcessingJob?.cancel()
        imageProcessingJob = null
        _uiState.update {
            it.copy(
                numMessages = null,
                isLoading = true,
                isImageAcceptable = false
            )
        }
    }

    fun getIsImageValidForSending(): Boolean {
        return uiState.value.isImageAcceptable && !uiState.value.isLoading
    }
    suspend fun updatePreview() {
        var generatedPreviewBitmap: Bitmap? = null
        try {
            _uiState.value.also {
                require (it.baseImageUri != null) { "Could not get original image URI "}

                val updatedPreviewBytesAndBitmap = imageUtils.getCompressedScaledBitmap(imageUri=it.baseImageUri, scaleFactor=_uiState.value.scaleFactor, quality=_uiState.value.quality)
                generatedPreviewBitmap = updatedPreviewBytesAndBitmap.bitmap
                val newUri = imageUtils
                    .saveShoutPreparedImageLocally(getNewWebPFilename(), updatedPreviewBytesAndBitmap.outputStream)

                withContext(Dispatchers.Main) {
                    updateUIStateWithNewModifiedImage(newUri, updatedPreviewBytesAndBitmap.bitmap, updatedPreviewBytesAndBitmap.outputStream)
                    generatedPreviewBitmap = null
                }
            }
        }
        catch (e: CancellationException) {
            throw e
        }
        catch(e: Exception) {
            loggingUtils.secureLog(e.message ?: "Error preparing preview image")
            _uiState.update { it.copy(isLoading = false) }
        } finally {
            generatedPreviewBitmap?.takeUnless { it.isRecycled }?.recycle()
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

    fun updateUIStateWithNewModifiedImage(
        newUri: Uri,
        newBitmap: Bitmap?,
        stream: ByteArrayOutputStream,
        isModified: Boolean? = null
    ) {
        val estimatedNumMessages = transportEncodingUtils.estimateNumTexts(stream.toByteArray())
        val isAcceptable = estimatedNumMessages <= Constants.MAX_NUM_MESSAGES_FOR_IMAGE
        val textColor = getMessageCountTextColor(isAcceptable)

        _uiState.update { currentState ->
            currentState.copy(
                modifiedImageUri = newUri,
                numMessages = estimatedNumMessages,
                textColor = textColor,
                isImageAcceptable = isAcceptable,
                previewBitmap = newBitmap,
                isLoading = false,
                isModified = isModified ?: currentState.isModified
            )
        }
    }


    fun updateSizeAndImage(newValue: Float) {
        val hasBeenModified = (newValue != _initialSizeValue) || (uiState.value.quality.toFloat() != _initialQualityValue)

        _uiState.update {
            it.copy(
                scaleFactor = newValue,
                isModified = hasBeenModified,
                numMessages = null,
                isLoading = true,
                isImageAcceptable = false
            )
        }

        imageProcessingJob?.cancel()
        imageProcessingJob = viewModelScope.launch(Dispatchers.IO) {
            updatePreview()
        }
    }

    fun updateQualityAndImage(newValue: Float) {
        val hasBeenModified = (newValue != _initialQualityValue) || (uiState.value.scaleFactor != _initialSizeValue)

        _uiState.update {
            it.copy(
                quality = newValue.toInt(),
                isModified = hasBeenModified,
                numMessages = null,
                isLoading = true,
                isImageAcceptable = false
            )
        }

        imageProcessingJob?.cancel()
        imageProcessingJob = viewModelScope.launch(Dispatchers.IO) {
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
