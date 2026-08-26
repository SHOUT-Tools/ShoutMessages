package org.fossify.messages.activities.shout

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bumptech.glide.Glide
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.viewBinding
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivityPrepareImageBinding
import org.fossify.messages.helpers.THREAD_TITLE
import tools.shout.mobile.Constants
import tools.shout.mobile.Constants.EXTRA_ORIGINAL_IMAGE_URI

class PrepareImageActivity : SimpleActivity() {

    private val viewModel: PrepareImageViewModel by viewModels()
    private val binding by viewBinding(ActivityPrepareImageBinding::inflate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)

        val originalUri = getOriginalImageUri()
        if (originalUri == null) {
            finish()
            return
        }

        viewModel.setup(applicationContext, originalUri, getName())
        setupBackground(originalUri)

        setupClickListeners()
        setupSliders()
        temporaryFixForEdges()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { uiState ->
                    setControlsVisibility(uiState.isEditing)

                    if (uiState.isEditing && uiState.isModified) {
                        binding.imageBackground.visibility = View.GONE
                        binding.imageModified.visibility = View.VISIBLE
                    } else {
                        binding.imageBackground.visibility = View.VISIBLE
                        binding.imageModified.visibility = View.GONE
                    }

                    // Update bitmapped preview if available
                    updatePreviewImage(uiState.previewBitmap)

                    // Update Labels & Actions
                    updateQualityLabel(uiState.textDescribingResolution.orEmpty())
                    updateIsImageAcceptable(uiState.isImageAcceptable)
                    updateNumMessages(uiState.numMessages)
                }
            }
        }
    }

    private fun setupBackground(uri: Uri) {
        Glide.with(this)
            .load(uri)
            .centerCrop()
            .into(binding.imageBackground)
    }

    private fun setControlsVisibility(shouldShow: Boolean) {
        binding.holderEditControls.visibility = if (shouldShow) View.VISIBLE else View.GONE
    }

    private fun setupClickListeners() {
        binding.buttonEdit.setOnClickListener {
            viewModel.toggleEditMode()
        }
        binding.buttonSend.setOnClickListener {
            finishActivityWithConfirmedImageAndSettings()
        }
        binding.buttonBack.setOnClickListener {
            finishActivityWithCancel()
        }
    }

    private fun updatePreviewImage(newBitmap: Bitmap?) {
        if (newBitmap == null) {
            binding.imageModified.setImageDrawable(null)
            return
        }

        Glide.with(this)
            .load(newBitmap)
            .centerCrop()
            .into(binding.imageModified)
    }

    private fun updateNumMessages(newTotal: Int) {
        binding.labelHowManyMessages.text = "This can be sent in $newTotal messages"
    }

    private fun updateIsImageAcceptable(isAcceptableNow: Boolean) {
        binding.buttonSend.isActivated = isAcceptableNow
    }

    private fun updateQualityLabel(newText: String) {
        binding.labelQuality.text = newText
    }

    private fun setupSliders() {
        binding.sliderSize.addOnChangeListener { _, newValue, _ ->
            viewModel.updateSizeAndImage(newValue)
        }

        binding.sliderQuality.addOnChangeListener { _, newValue, _ ->
            viewModel.updateQualityAndImage(newValue)
        }
    }

    private fun finishActivityWithCancel() {
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun finishActivityWithConfirmedImageAndSettings() {
        viewModel.uiState.value.modifiedImageUri?.let { uri ->
            val resultIntent = Intent().apply {
                putExtra(Constants.EXTRA_MODIFIED_IMAGE_URI, uri.toString())
                putExtra(Constants.EXTRA_IMAGE_SCALE_FACTOR, viewModel.uiState.value.scaleFactor)
                putExtra(Constants.EXTRA_IMAGE_QUALITY, viewModel.uiState.value.quality)
                putExtra(Constants.EXTRA_ESTIMATED_NUM_SHOUTS, viewModel.uiState.value.numMessages)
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

    private fun getName(): String? {
        return intent.getStringExtra(THREAD_TITLE)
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
