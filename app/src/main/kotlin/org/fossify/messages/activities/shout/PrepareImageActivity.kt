package org.fossify.messages.activities.shout

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.activity.viewModels
import androidx.annotation.ColorInt
import org.fossify.commons.extensions.getByteArray
import org.fossify.commons.extensions.viewBinding
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivityPrepareImageBinding
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.images.ImageUtils
import java.io.IOException
import java.text.MessageFormat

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

        binding.select.setOnClickListener {
            openImagePicker()
        }
        binding.tvImageCaption.visibility = View.INVISIBLE
        binding.buttonSend.setOnClickListener {
            handleConfirmImage()
        }
        binding.buttonCancel.setOnClickListener {
            handleCancelActivity()
        }

        setupSpinners()

        val view = binding.root
        setContentView(view)
    }

    private fun setupSpinners() {
        // Set quality spinner options
        val adapter = ArrayAdapter.createFromResource(
            applicationContext,
            R.array.qualityOptions, android.R.layout.simple_spinner_item
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)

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

    // TODO: Have this come from state update
    private fun handleConfirmImage() {
        viewModel.imageUri?.also {

            val resultIntent = Intent().apply {
                putExtra(Constants.EXTRA_IMAGE_URI, it.toString())
                putExtra(Constants.EXTRA_IMAGE_SCALE_FACTOR, viewModel.scaleFactor)
                putExtra(Constants.EXTRA_IMAGE_QUALITY, viewModel.quality)
                putExtra(Constants.EXTRA_ESTIMATED_NUM_SHOUTS, viewModel.numMessages)

            }
            setResult(RESULT_OK, resultIntent)
            finish()
        }
    }

    private fun handleCancelActivity() {
        setResult(RESULT_CANCELED)
        finish()
    }

    override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
        val r = resources
        when (parent.id) {
            binding.spinnerQuality.id -> {
                // Handle quality spinner item selected
                val qualityValues = r.getIntArray(R.array.qualities)
                viewModel.quality = qualityValues[pos]
                updatePreview()
            }

            binding.spinnerDownscale.id -> {
                // Handle downscale spinner item selected
                val downscaleValues = r.getIntArray(R.array.downscales)
                viewModel.scaleFactor = 1.0f / downscaleValues[pos].toFloat()
                updatePreview()
            }
        }
        this.updateMessageCountEstimate()
    }

    fun canSelectImage(): Boolean {
        return viewModel.numMessages < Constants.MAX_MESSAGES &&
            viewModel.imageUri != null
    }

    fun maybeUpdateSelectButton() {
        val canSelect = this.canSelectImage()
//        (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = canSelect
    }

    val imageResolution: String
        get() {
            viewModel.bmpImagePreview?.also {
                val height = it.height
                val width = it.width
                return String.format("%d x %d", width, height)
            }
            return "?"      // TODO: ?
        }

    // TODO: Have this come from state update

    fun updatePreview() {
        if (viewModel.imageUri != null) {
            try {
                viewModel.bmpImagePreview = imageUtils.getCompressedScaledBitmap(this.imageUri, this.scaleFactor, quality)
                binding.imageView.apply {
                    setImageBitmap(viewModel.bmpImagePreview)
                }
                binding.tvImageCaption.apply {
                    visibility = View.VISIBLE
                    setText("Send image with resolution: " + imageResolution)
                }
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }

    @get:ColorInt
    val messageCountTextColor: Int
        get() {
            val exceedsLimit = viewModel.numMessages > Constants.MAX_MESSAGES
            val meritsWarning = viewModel.numMessages >= Constants.WARN_IF_THIS_MANY_MESSAGES
            if (exceedsLimit) return Color.RED
            else if (meritsWarning) return Color.rgb(200, 100, 0)
            else return Color.BLACK
        }

    fun updateMessageCountEstimate() {
        viewModel.imageUri?.also {
            try {
                binding.tvMessageCount.apply {
                    val bytes = getBytesForImage() ?: return
                    val sendableShoutTexts = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, getSessionId())
                    viewModel.numMessages = sendableShoutTexts.count()
                    val shouldWarnOfTooManyMessages = viewModel.numMessages > Constants.WARN_IF_THIS_MANY_MESSAGES
                    val overPasteLimit = viewModel.numMessages > Constants.PASTE_MESSAGE_LIMIT
                    val messagesText = MessageFormat.format("Approximately {0} messages required", numMessages)
                    binding.tvMessageCount.apply {
                        text = messagesText
                    }

                    return
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Log.e(Constants.TAG, "Problem updating message count!")
            }
        }
        maybeUpdateSelectButton()
    }

    override fun onNothingSelected(parent: AdapterView<*>?) {
        // Another interface callback
    }

    fun openImagePicker() {
        val gallery = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.INTERNAL_CONTENT_URI)
        startActivityForResult(gallery, SELECT_IMAGE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK) {
            if (requestCode == SELECT_IMAGE) {
                viewModel.imageUri = data?.data
                updatePreview()
                this.updateMessageCountEstimate()
            }
        }
    }

    private fun getBytesForImage(): ByteArray? {
        return imageUtils.getCompressedScaledBitmap(viewModel.imageUri, viewModel.scaleFactor, viewModel.quality)?.getByteArray()

    }

    fun cleanUpAndHideImage() {
        binding.imageView.setImageResource(0)
        binding.tvImageCaption.visibility = View.INVISIBLE
        viewModel.clearImage()
        updateMessageCountEstimate()
        maybeUpdateSelectButton()
    }

    fun getSessionId(): ThreadId {
        val id = intent.getLongExtra(Constants.EXTRA_SESSION_ID, 0)
        return id

    }

    class ShoutImageSelection(var imageUri: Uri?, var quality: Int, var scaleFactor: Float)

    companion object {
        private const val SELECT_IMAGE = 100
    }
}
