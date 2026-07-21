package org.fossify.messages.activities.shout

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewbinding.ViewBinding
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.viewBinding
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivityPrepareImageBinding
import tools.shout.mobile.Constants
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.images.ImageUtils

class PrepareImageActivity : SimpleActivity(), AdapterView.OnItemSelectedListener {

    val viewModel: PrepareImageViewModel by viewModels()

    // Activity state vars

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
                require(getPhoneNumber() != null) { "No phone number for image preparation screen to work with "}
                viewModel.setup(applicationContext, getPhoneNumber()!!)
                viewModel.uiState.collect { newUiState ->

                    newUiState.previewBitmap?.also { bitmap ->
                        updatePreviewImage(bitmap)
                    }

                    newUiState.textResolution?.also {
                        updatePreviewCaption(it)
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

        setupInitialUIState()
        setupClickListeners()
        setupChoosers()

        val view = binding.root
        setContentView(view)
        temporaryFixForEdges(binding)
    }

    private fun setupInitialUIState() {
        binding.tvImageCaption.visibility = View.INVISIBLE
    }

    private fun setupClickListeners() {
        binding.select.setOnClickListener {
            launchImagePicker()
        }
        binding.buttonSend.setOnClickListener {
            finishActivityWithConfirmedImage()
        }
        binding.buttonCancel.setOnClickListener {
            finishActivityWithCancel()
        }
    }

    // Begin: UI update

    fun updatePreviewImage(newBitmap: Bitmap?) {
        binding.imageView.apply {
            setImageBitmap(newBitmap)
        }
    }

    fun updatePreviewCaption(newString: String?) {
        binding.tvImageCaption.apply {
            visibility = if (newString != null) { View.VISIBLE } else { View.INVISIBLE }
            text = newString
        }
    }

    fun updateNumMessages(newTotal: Int) {
        binding.tvNumMessages.visibility = View.VISIBLE
        binding.tvNumMessages.text = "This image can be sent in approximately ${newTotal.toString()} SMS messages."
    }

    fun updateMessageColor(newColor: Int) {
        binding.tvNumMessages.setTextColor(newColor)
    }

    fun updateIsImageAcceptable(isAcceptableNow: Boolean) {
        binding.buttonSend.isActivated = isAcceptableNow
    }

    // End: UI update


    // Begin: Choosers

    private fun setupChoosers() {
        val adapter = ArrayAdapter.createFromResource(
            this,
            R.array.qualityOptions, R.layout.spinner_image_prep
        )
        adapter.setDropDownViewResource(R.layout.spinner_image_prep)

        binding.spinnerQuality.apply {
            setAdapter(adapter)
            onItemSelectedListener = this@PrepareImageActivity
            setSelection(0)
        }

        // Set downscale spinner options
        val adapterDownscale = ArrayAdapter.createFromResource(
            applicationContext,
            R.array.downscaleOptions, android.R.layout.simple_spinner_item
        )
        adapterDownscale.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)

        binding.spinnerDownscale.apply {
            setAdapter(adapterDownscale)
            onItemSelectedListener = this@PrepareImageActivity
            setSelection(2)
        }
    }

    override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
        val r = resources
        when (parent.id) {
            binding.spinnerQuality.id -> {
                // Handle quality spinner item selected
                val qualityValues = r.getIntArray(R.array.qualities)
                viewModel.setQuality(qualityValues[pos])
            }

            binding.spinnerDownscale.id -> {
                // Handle downscale spinner item selected
                val downscaleValues = r.getIntArray(R.array.downscales)
                viewModel.setScaleFactor(1.0f / downscaleValues[pos].toFloat())
            }
        }
    }

    // End: Choosers

    // Begin: Image picker

    fun launchImagePicker() {
        val gallery = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.INTERNAL_CONTENT_URI)
        startActivityForResult(gallery, REQUEST_CODE_SELECT_IMAGE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK) {
            if (requestCode == REQUEST_CODE_SELECT_IMAGE) {
                viewModel.setSourceImage(data?.data)
            }
        }
    }

    override fun onNothingSelected(parent: AdapterView<*>?) {}


    // End: Image picker


    private fun finishActivityWithCancel() {
        setResult(RESULT_CANCELED)
        finish()
    }

    private fun finishActivityWithConfirmedImage() {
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

    private fun getPhoneNumber(): String? {
        return intent.getStringExtra(EXTRA_PHONE_NUMBER)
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
