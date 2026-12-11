package org.fossify.messages.activities.shout

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.viewBinding
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivityPrepareImageBinding
import org.fossify.messages.helpers.THREAD_TITLE
import tools.shout.mobile.Constants
import tools.shout.mobile.Constants.EXTRA_ORIGINAL_IMAGE_URI
import kotlin.time.Duration.Companion.milliseconds

class PrepareImageActivity : SimpleActivity() {

    private val debounceMs = 2000.milliseconds

    private val viewModel: PrepareImageViewModel by viewModels()
    private val binding by viewBinding(ActivityPrepareImageBinding::inflate)

    private var displayedPreviewBitmap: Bitmap? = null

    private val sliderSizeProgressFlow = MutableSharedFlow<Float>()
    private val sliderQualityProgressFlow = MutableSharedFlow<Float>()

    val imageIsSmallEnoughToSend: Boolean
        get() = viewModel.getIsImageValidForSending()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        val originalUri = getOriginalImageUri()
        if (originalUri == null) {
            finish()
            return
        }

        viewModel.setup(applicationContext, originalUri, getName(),
            binding.sliderSize.value, binding.sliderQuality.value)

        setupBackground(originalUri)
        setupClickListeners()
        setupSliders()
        setupLabels()

        temporaryFixForEdges()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { uiState ->
                    setControlsVisibility(uiState.isEditing)

                    if (uiState.isEditing) {
                        binding.layout.setBackgroundColor(resources.getColor(R.color.background_color, theme))
                    } else {
                        binding.layout.setBackgroundColor(resources.getColor(R.color.ok_thanks_black, theme))
                    }

                    if (uiState.isEditing && uiState.isModified) {
                        binding.imageOriginalBackground.visibility = View.INVISIBLE
                        binding.imageModified.visibility = View.VISIBLE
                    } else {
                        binding.imageOriginalBackground.visibility = View.VISIBLE
                        binding.imageModified.visibility = View.GONE
                    }

                    binding.buttonEdit.isActivated = uiState.isEditing
                    binding.buttonEdit.isEnabled = !uiState.isLoading

                    if (binding.sliderSize.value != uiState.scaleFactor) {
                        binding.sliderSize.value = uiState.scaleFactor
                    }
                    if (!uiState.isLoading) {
                        binding.imageOriginalBackground.scaleX = uiState.scaleFactor
                        binding.imageOriginalBackground.scaleY = uiState.scaleFactor
                        binding.imageModified.scaleX = uiState.scaleFactor
                        binding.imageModified.scaleY = uiState.scaleFactor
                    }
                    val scaleFactor = (uiState.scaleFactor * 100).toInt()
                    binding.labelSizeStatus.text = "$scaleFactor% of original"

                    if (binding.sliderQuality.value.toInt() != uiState.quality) {
                        binding.sliderQuality.value = uiState.quality.toFloat()
                    }
                    binding.labelQualityStatus.text = "${uiState.quality}% of original"

                    updatePreviewImage(uiState.previewBitmap)
                    updateIsImageAcceptable(uiState.isImageAcceptable)
                    updateNumMessages(uiState.numMessages, uiState.isLoading)
                }
            }
        }
    }

    private fun setupBackground(uri: Uri) {
        Glide.with(this)
            .load(uri)
            .fitCenter()
            .into(binding.imageOriginalBackground)
    }

    private fun setControlsVisibility(shouldShow: Boolean) {
        binding.holderEditControls.visibility = if (shouldShow) View.VISIBLE else View.GONE
    }

    private fun setupClickListeners() {
        binding.buttonEdit.setOnClickListener {
            viewModel.toggleEditMode()
        }
        binding.buttonSend.setOnClickListener {
            if (imageIsSmallEnoughToSend) {
                finishActivityWithConfirmedImageAndSettings()
            }
        }
        binding.buttonInfo.setOnClickListener {
            launchInfoExplainer()
        }
        binding.buttonBack.setOnClickListener {
            finishActivityWithCancel()
        }
    }

    private fun updatePreviewImage(newBitmap: Bitmap?) {
        if (newBitmap == null || newBitmap === displayedPreviewBitmap) {
            return
        }

        displayedPreviewBitmap = newBitmap
        Glide.with(this)
            .load(newBitmap)
            .fitCenter()
            .into(binding.imageModified)
    }

    private fun updateNumMessages(newTotal: Int?, isLoading: Boolean) {
        if (newTotal != null) {
            val isAcceptable = viewModel.uiState.value.isImageAcceptable
            val textColor = viewModel.getMessageCountTextColor(isAcceptable)
            binding.labelHowManyMessages.setTextColor(textColor)

            val newText = if (isAcceptable) "This can be sent in $newTotal messages" else "This would take $newTotal messages to send"
            binding.labelHowManyMessages.text = newText

            setSendButtonStatusBasedOnAcceptability(isAcceptable && !isLoading)
        }
        else {
            binding.labelHowManyMessages.text = if (isLoading) "Getting image ready..." else "Could not calculate image size"
            setSendButtonStatusBasedOnAcceptability(false)
        }
    }

    private fun updateIsImageAcceptable(isAcceptableNow: Boolean) {
        binding.buttonSend.isActivated = isAcceptableNow
    }

    private fun setSendButtonStatusBasedOnAcceptability(isAcceptable: Boolean) {
        if (isAcceptable) {
            binding.buttonSend.isEnabled = true
            binding.buttonSend.background.setTint(resources.getColor(R.color.ok_thanks_primary, applicationContext.theme))
        }
        else {
            binding.buttonSend.isEnabled = false
            binding.buttonSend.background.setTint(resources.getColor(R.color.ok_thanks_gray, applicationContext.theme))
        }
    }

    private fun setupSliders() {
        lifecycleScope.launch {
            sliderSizeProgressFlow
                .debounce(debounceMs)
                .collect {
                    viewModel.updateSizeAndImage(it)
                }
        }

        lifecycleScope.launch {
            sliderQualityProgressFlow
                .debounce(debounceMs)
                .collect {
                    viewModel.updateQualityAndImage(it)
                }
        }

        binding.sliderSize.addOnChangeListener { _, newValue, fromUser ->
            if (fromUser) {
                markImageProcessing()
                binding.imageOriginalBackground.scaleX = newValue
                binding.imageOriginalBackground.scaleY = newValue
                binding.imageModified.scaleX = newValue
                binding.imageModified.scaleY = newValue
                lifecycleScope.launch {
                    sliderSizeProgressFlow.emit(newValue)
                }

                val scaleFactor = (newValue * 100).toInt().toString()
                binding.labelSizeStatus.text = "$scaleFactor% of original"
                setNumMessagesToCalculating()
            }
        }

        binding.sliderQuality.addOnChangeListener { _, newValue, fromUser ->
            if (fromUser) {
                markImageProcessing()
                lifecycleScope.launch {
                    sliderQualityProgressFlow.emit(newValue)
                }
                binding.labelQualityStatus.text = "${newValue.toInt()}% of original"
                setNumMessagesToCalculating()
            }
        }
    }

    private fun markImageProcessing() {
        viewModel.markImageProcessing()
        binding.buttonEdit.isEnabled = false
        setSendButtonStatusBasedOnAcceptability(false)
        setNumMessagesToCalculating()
    }

    private fun setupLabels() {
        val name = getName()
        binding.labelSendingToRecipient.text = "Send to $name (secure)"
        binding.labelSize.text = "Size"
        binding.labelQuality.text = "Quality"
    }

    private fun finishActivityWithCancel() {
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun finishActivityWithConfirmedImageAndSettings() {
        viewModel.uiState.value.modifiedImageUri?.let { uri ->
            val resultIntent = Intent().apply {
                putExtra(Constants.EXTRA_MODIFIED_IMAGE_URI, uri.toString())
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }

    private fun getOriginalImageUri(): Uri? {
        val imageUriString = intent.getStringExtra(EXTRA_ORIGINAL_IMAGE_URI) ?: return null
        return try {
            Uri.parse(imageUriString)
        } catch (e: Exception) {
            null
        }
    }

    private fun getName(): String {
        return intent.getStringExtra(THREAD_TITLE)?.takeIf { it.isNotBlank() } ?: "recipient"
    }

    private fun launchInfoExplainer() {
        AlertDialog.Builder(this)
            .setTitle(R.string.about_message_delivery_headline)
            .setMessage(R.string.about_message_delivery)
            .setPositiveButton(R.string.ok) { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    private fun setNumMessagesToCalculating() {
        binding.labelHowManyMessages.text = "Calculating..."
    }

    private fun temporaryFixForEdges() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val barsAndKeyboard = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )

            view.setPadding(
                barsAndKeyboard.left,
                barsAndKeyboard.top,
                barsAndKeyboard.right,
                barsAndKeyboard.bottom
            )
            insets
        }
    }

}
