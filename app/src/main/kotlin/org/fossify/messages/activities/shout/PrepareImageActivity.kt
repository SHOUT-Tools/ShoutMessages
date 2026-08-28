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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.sample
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

    private val sliderSizeProgressFlow = MutableStateFlow(0.5f)
    private val sliderQualityProgressFlow = MutableStateFlow(50f)


    val imageIsSmallEnoughToSend: Boolean
        get() = viewModel.uiState.value.isImageAcceptable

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
        setupLabels()

        temporaryFixForEdges()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { uiState ->
                    setControlsVisibility(uiState.isEditing)

                    if (uiState.isEditing && uiState.isModified) {
                        binding.imageOriginalBackground.visibility = View.INVISIBLE
                        binding.imageModified.visibility = View.VISIBLE
                    } else {
                        binding.imageOriginalBackground.visibility = View.VISIBLE
                        binding.imageModified.visibility = View.GONE
                    }

                    binding.buttonEdit.isActivated = uiState.isEditing

                    updatePreviewImage(uiState.previewBitmap)

                    updateQualityLabel(getTextDescribingQuality())
                    updateSizeLabel(getTextDescribingSize())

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
        if (newBitmap == null) {
//            binding.imageModified.setImageDrawable(null)
            return
        }

        Glide.with(this)
            .load(newBitmap)
            .centerCrop()
            .into(binding.imageModified)
    }

    private fun updateNumMessages(newTotal: Int?) {
        if (newTotal != null) {
            val isAcceptable = viewModel.uiState.value.isImageAcceptable
            val textColor = viewModel.getMessageCountTextColor(isAcceptable)
            binding.labelHowManyMessages.setTextColor(textColor)
            binding.labelHowManyMessages.text = "This can be sent in $newTotal messages"
        }
        else {
            binding.labelHowManyMessages.text = "Adjust sliders to make image small enough to send over SMS"
        }
    }

    private fun updateIsImageAcceptable(isAcceptableNow: Boolean) {
        binding.buttonSend.isActivated = isAcceptableNow
    }

    private fun updateQualityLabel(newText: String) {
        binding.labelQualityStatus.text = newText
    }

    private fun updateSizeLabel(newText: String) {
        binding.labelSizeStatus.text = newText
    }

    private fun setupSliders() {
        lifecycleScope.launch {
            sliderSizeProgressFlow
                .sample(33)
                .distinctUntilChanged()
                .collect {
                    viewModel.updateSizeAndImage(it)
                }

            sliderQualityProgressFlow
                .sample(33)
                .distinctUntilChanged()
                .collect {
                    viewModel.updateQualityAndImage(it)
                }
        }

        binding.sliderSize.addOnChangeListener { _, newValue, _ ->
            binding.imageModified.scaleX = newValue
            binding.imageModified.scaleY = newValue
            sliderSizeProgressFlow.value = newValue
        }

        binding.sliderQuality.addOnChangeListener { _, newValue, _ ->
            sliderQualityProgressFlow.value = newValue
        }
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

    private fun getName(): String? {
        return intent.getStringExtra(THREAD_TITLE) ?: "recipient"
    }

    private fun launchInfoExplainer() {
//        AlertDialog.Builder(applicationContext)
//            .setTitle(R.string.about_message_delivery_headline)
//            .setMessage(R.string.about_message_delivery)
//            .setPositiveButton(R.string.ok) { dialog, _ ->
//                dialog.dismiss()
//            }
//            .show()
    }

    private fun getTextDescribingSize(): String {
        val scaleFactor = (viewModel.uiState.value.scaleFactor * 100).toInt().toString()
        return "$scaleFactor% less than original"
    }


    private fun getTextDescribingQuality(): String {
        val quality = viewModel.uiState.value.quality
        return "$quality% less than original"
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
