package org.fossify.messages.activities

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.annotation.ColorInt
import org.fossify.commons.extensions.getByteArray
import org.fossify.commons.extensions.viewBinding
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityPrepareImageBinding
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants
import org.gisa.shout.services.codec.TransportEncodingUtils
import org.gisa.shout.services.content.handlers.ShoutSMSCategory
import org.gisa.shout.services.images.ImageUtils
import java.io.IOException
import java.text.MessageFormat

// TODO: Cache image

class PrepareImageActivity : SimpleActivity(), AdapterView.OnItemSelectedListener {

    // UI elements


    // Activity state vars
    var imageUri: Uri? = null
    var quality: Int = 50
    var scaleFactor: Float = 1.0f
    var bmpImagePreview: Bitmap? = null
    var numMessages: Int = 0
    var sharedPref: SharedPreferences? = null

    private val binding by viewBinding(ActivityPrepareImageBinding::inflate)

    private lateinit var imageUtils: ImageUtils
    private lateinit var transportEncodingUtils: TransportEncodingUtils

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val context = applicationContext

        imageUtils = ImageUtils(context)
        transportEncodingUtils = TransportEncodingUtils(context)

        binding.select.setOnClickListener {
            openImagePicker()
        }
        binding.tvImageCaption.visibility = View.INVISIBLE

        setupSpinners()
        this.sharedPref = getPreferences(MODE_PRIVATE)
        setupAlertDialog()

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

    private fun setupAlertDialog(): AlertDialog {
        val builder = AlertDialog.Builder(applicationContext)

        builder.setView(binding.layout)
            .setPositiveButton("Select") { dialog, id ->
                if (imageUri != null) {

                    // TODO: Or just return processed image?

                    val resultIntent = Intent().apply {
                        putExtra(Constants.EXTRA_IMAGE_URI, imageUri)
                        putExtra(Constants.EXTRA_QUALITY, quality)
                        putExtra(Constants.EXTRA_SCALE_FACTOR, scaleFactor)
                    }
                    setResult(Activity.RESULT_OK, resultIntent)
                    finish()
                }
            }
            .setNegativeButton(
                org.fossify.commons.R.string.cancel
            ) { dialog, id ->
                setResult(Activity.RESULT_CANCELED)
                finish()
            }
        return builder.create()
    }


    override fun onItemSelected(parent: AdapterView<*>, view: View?, pos: Int, id: Long) {
        val r = resources
        when (parent.id) {
            binding.spinnerQuality.id -> {
                // Handle quality spinner item selected
                val qualityValues = r.getIntArray(R.array.qualities)
                this.quality = qualityValues[pos]
                updatePreview()
            }

            binding.spinnerDownscale.id -> {
                // Handle downscale spinner item selected
                val downscaleValues = r.getIntArray(R.array.downscales)
                this.scaleFactor = 1.0f / downscaleValues[pos].toFloat()
                updatePreview()
            }
        }
        this.updateMessageCountEstimate()
    }

    fun canSelectImage(): Boolean {
        return this.numMessages < Constants.MAX_MESSAGES &&
            this.imageUri != null
    }

    fun maybeUpdateSelectButton() {
        val canSelect = this.canSelectImage()
//        (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = canSelect
    }

    val imageResolution: String
        get() {
            if (this.bmpImagePreview != null) {
                val height = this.bmpImagePreview!!.getHeight()
                val width = this.bmpImagePreview!!.getWidth()
                return String.format("%d x %d", width, height)
            } else return "?"
        }

    fun updatePreview() {
        if (imageUri != null) {
            try {
                this.bmpImagePreview = imageUtils.getCompressedScaledBitmap(this.imageUri, this.scaleFactor, quality)
                binding.imageView.apply {
                    setImageBitmap(bmpImagePreview)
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
            val over_limit = this.numMessages > Constants.MAX_MESSAGES
            val over_warn_limit = this.numMessages >= Constants.WARN_MESSAGES
            if (over_limit) return Color.RED
            else if (over_warn_limit) return Color.rgb(200, 100, 0)
            else return Color.BLACK
        }

    fun updateMessageCountEstimate() {
        if (imageUri != null) {
            try {
                binding.tvMessageCount.apply {
                    val bytes = getBytesForImage() ?: return
                    val threadId = getThreadId()
                    if (threadId < 1 ) { throw Error("Could not get thread ID") }
                    val sendableShoutTexts = transportEncodingUtils.encodeAndEncryptData(bytes, ShoutSMSCategory.DATA, threadId)
                    numMessages = sendableShoutTexts.count()
                    val shouldWarnOfTooManyMessages = numMessages > Constants.WARN_MESSAGES
                    val overPasteLimit = numMessages > Constants.PASTE_MESSAGE_LIMIT
                    val messagesText = MessageFormat.format("Approximately {0} messages required", numMessages)
                    binding.tvMessageCount.apply {
                        setText(messagesText)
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
                imageUri = data?.data
                updatePreview()
                this.updateMessageCountEstimate()
            }
        }
    }

    private fun getBytesForImage(): ByteArray? {
        return imageUtils.getCompressedScaledBitmap(imageUri, scaleFactor, quality)?.getByteArray()

    }

    fun cleanUpAndHideImage() {
        binding.imageView.setImageResource(0)
        binding.tvImageCaption.visibility = View.INVISIBLE
        imageUri = null
        updateMessageCountEstimate()
        maybeUpdateSelectButton()
    }

    fun getThreadId(): ThreadId {
        val id = intent.getLongExtra(Constants.EXTRA_IMAGE_URI, 0)
        return id

    }

    class ShoutImageSelection(var imageUri: Uri?, var quality: Int, var scaleFactor: Float)

    companion object {
        private const val SELECT_IMAGE = 100
    }
}
