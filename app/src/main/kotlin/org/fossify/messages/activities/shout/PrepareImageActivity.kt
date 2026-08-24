package org.fossify.messages.activities.shout

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.transition.Transition
import android.view.View
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewbinding.ViewBinding
import com.bumptech.glide.Glide
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.viewBinding
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivityPrepareImageBinding
import org.fossify.messages.helpers.THREAD_TITLE
import tools.shout.mobile.Constants
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.images.ImageUtils
import java.io.InputStream
import androidx.core.graphics.drawable.toDrawable
import com.bumptech.glide.request.target.CustomTarget
import tools.shout.mobile.Constants.EXTRA_ORIGINAL_IMAGE_URI


class PrepareImageActivity : SimpleActivity() {

    val viewModel: PrepareImageViewModel by viewModels()

    private val binding by viewBinding(ActivityPrepareImageBinding::inflate)

    private lateinit var imageUtils: ImageUtils
    private lateinit var transportEncodingUtils: TransportEncodingUtils
    private lateinit var sharedPref: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val context = applicationContext

        imageUtils = ImageUtils(context)
        transportEncodingUtils = TransportEncodingUtils(context)
        this.sharedPref = getPreferences(MODE_PRIVATE)

        lifecycleScope.launch {

            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.setup(applicationContext, getOriginalImageUri(),  getName())
                viewModel.uiState.collect { newUiState ->

                    newUiState.isEditing.also {
                        if (it) { setupEditModeUI(true, newUiState.isModified) } else { setupEditModeUI(false) }
                    }

                    newUiState.previewBitmap?.also { bitmap ->
                        updatePreviewImage(bitmap)
                    }

                    newUiState.textResolution?.also {

                    }

                    newUiState.isImageAcceptable.also {
                        updateIsImageAcceptable(it)
                    }

                    newUiState.numMessages.also {
                        updateNumMessages(it)
                    }

                }
            }
        }

        setupBackground()
        setupClickListeners()
        setupSliders()

        val view = binding.root
        setContentView(view)
        temporaryFixForEdges(binding)
    }

    private fun setupBackground() {
        Glide.with(this)
            .load(getOriginalImageUri())
            .into(object : CustomTarget<Drawable>() {
                override fun onResourceReady(
                    resource: Drawable,
                    transition: com.bumptech.glide.request.transition.Transition<in Drawable>?
                ) {
                    binding.layout.background = resource
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    binding.layout.background = placeholder
                }
            })
    }

    private fun setupEditModeUI(isEditing: Boolean, isModified: Boolean = false) {
        if (!isEditing) {
            binding.layout.background.alpha = 1
            binding.holderAllControls.visibility = View.GONE
            binding.imageModified.visibility = View.GONE
        }
        else {
            binding.holderAllControls.visibility = View.VISIBLE
            if (isModified) {
                binding.imageModified.visibility = View.VISIBLE

                binding.layout.background.alpha = 0
                binding.layout.setBackgroundColor(resources.getColor(R.color.text_color_white, applicationContext.theme))

                viewModel.getModifiedImage().also {
                    Glide.with(this)
                        .load(it)
                        .into(binding.imageModified)

                }

            }
        }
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

    // Begin: UI update

    fun updatePreviewImage(newBitmap: Bitmap?) {
        binding.imageModified.setImageBitmap(newBitmap)
    }

    fun updateNumMessages(newTotal: Int) {
        binding.labelHowManyMessages.text = "This can be sent in approximately \${newTotal.toString()} messages."
    }

    fun updateIsImageAcceptable(isAcceptableNow: Boolean) {
        binding.buttonSend.isActivated = isAcceptableNow
    }

    // End: UI update


    // Begin: Choosers

    private fun setupSliders() {

    }

    // End: Choosers

    // Begin: Image picker

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK) {
            if (requestCode == REQUEST_CODE_SELECT_IMAGE) {
                viewModel.setSourceImage(data?.data)
            }
        }
    }


    // End: Image picker


    private fun finishActivityWithCancel() {
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun finishActivityWithConfirmedImageAndSettings() {
        viewModel.uiState.value.modifiedImageUri?.also {
            val resultIntent = Intent().apply {
                putExtra(Constants.EXTRA_MODIFIED_IMAGE_URI, it.toString())
                putExtra(Constants.EXTRA_IMAGE_SCALE_FACTOR, viewModel.uiState.value.scaleFactor)
                putExtra(Constants.EXTRA_IMAGE_QUALITY, viewModel.uiState.value.quality)
                putExtra(Constants.EXTRA_ESTIMATED_NUM_SHOUTS, viewModel.uiState.value.numMessages)
            }
            setResult(RESULT_OK, resultIntent)
            finish()
        } ?: throw Error("Couldn't find an imageUri.")
    }

    private fun getOriginalImageUri(): Uri {
        try {
            val imageUriString= intent.getStringExtra(EXTRA_ORIGINAL_IMAGE_URI)
            return Uri.parse(imageUriString) ?: throw Exception("Could not parse original image URI")
        }
        catch(e: Exception) {
            throw e
        }
    }

    private fun getName(): String? {
        return intent.getStringExtra(THREAD_TITLE)
    }


    // Begin: From Intent

    private fun temporaryFixForEdges(binding: ViewBinding) {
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

    companion object {
        private const val REQUEST_CODE_SELECT_IMAGE = 100
    }
}
