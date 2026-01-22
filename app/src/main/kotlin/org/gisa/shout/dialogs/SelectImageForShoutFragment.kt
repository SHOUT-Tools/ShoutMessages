package org.gisa.shout.dialogs

import android.app.Activity
import android.app.Dialog
import android.content.*
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.annotation.ColorInt
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import org.fossify.messages.R
import org.fossify.messages.databinding.FragmentSelectImageBinding
import org.gisa.shout.Constants
import org.gisa.shout.Constants.TAG
import org.gisa.shout.services.images.ImageUtils
import java.io.IOException
import java.text.MessageFormat

class SelectImageForShoutFragment : DialogFragment(), AdapterView.OnItemSelectedListener {
    private val sendStyle: Constants.SMS_SEND_STYLE = Constants.SMS_SEND_STYLE.SMS_APP_INTENT

    // UI elements

    var listener: SelectShoutImageDialogListener? = null
    private var contentResolver: ContentResolver? = null

    // Activity state vars
    var imageUri: Uri? = null
    var quality: Int = 50
    var scaleFactor: Float = 1.0f
    var bmpImagePreview: Bitmap? = null
    var n_messages: Int = 0
    var sharedPref: SharedPreferences? = null
    private var activity: Activity? = null

    private var _binding: FragmentSelectImageBinding? = null
    private val binding get() = _binding!!

    private lateinit var imageUtils: ImageUtils

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        _binding = FragmentSelectImageBinding.inflate(layoutInflater)
        val view = binding.root
        return view
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireActivity().applicationContext
        imageUtils = ImageUtils(context)

        this.contentResolver = requireActivity().contentResolver

        binding.select.setOnClickListener { openImagePicker() }
        binding.tvImageCaption.visibility = View.INVISIBLE


        // Set quality spinner options
        val adapter = ArrayAdapter.createFromResource(
            context,
            R.array.qualityOptions, android.R.layout.simple_spinner_item
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerQuality.apply {
            setAdapter(adapter)
            onItemSelectedListener = this@SelectImageForShoutFragment
            setSelection(0)
        }

        // Set downscale spinner options
        val adapterDownscale = ArrayAdapter.createFromResource(
            context,
            R.array.downscaleOptions, android.R.layout.simple_spinner_item
        )
        adapterDownscale.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)

        binding.spinnerDownscale.apply {
            setAdapter(adapterDownscale)
            onItemSelectedListener = this@SelectImageForShoutFragment
            setSelection(2)
        }

        this.sharedPref = requireActivity().getPreferences(Context.MODE_PRIVATE)

        val f: Fragment = this

        val builder = AlertDialog.Builder(context)
        builder.setView(binding.layout)
            .setPositiveButton("Select", object : DialogInterface.OnClickListener {
                override fun onClick(dialog: DialogInterface?, id: Int) {
                    if (imageUri != null) {
                        val res = ShoutImageSelection(imageUri, quality, scaleFactor)
                        listener!!.onImageSelectorDialogPositiveClick(this@SelectImageForShoutFragment, res)
                    }
                }
            })
            .setNegativeButton(
                org.fossify.commons.R.string.cancel
            ) { dialog, id -> listener!!.onImageSelectorDialogNegativeClick(this@SelectImageForShoutFragment) }
        return builder.create()
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        try {
            listener = context as SelectShoutImageDialogListener
        } catch (e: ClassCastException) {
            throw ClassCastException(
                this@SelectImageForShoutFragment.activity.toString()
                    + " must implement SendDialogListener"
            )
        }
    }

    interface SelectShoutImageDialogListener {
        fun onImageSelectorDialogPositiveClick(dialog: DialogFragment?, result: ShoutImageSelection?)
        fun onImageSelectorDialogNegativeClick(dialog: DialogFragment?)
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
        return this.n_messages < Constants.MAX_MESSAGES &&
            this.imageUri != null
    }

    fun maybeUpdateSelectButton() {
        val canSelect = this.canSelectImage()
        (dialog as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = canSelect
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
                this.bmpImagePreview = imageUtils.getCompressedScaledBitmap(this.contentResolver, this.imageUri, this.scaleFactor, quality)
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
            val over_limit = this.n_messages > Constants.MAX_MESSAGES
            val over_warn_limit = this.n_messages >= Constants.WARN_MESSAGES
            if (over_limit) return Color.RED
            else if (over_warn_limit) return Color.rgb(200, 100, 0)
            else return Color.BLACK
        }

    fun updateMessageCountEstimate() {
        if (imageUri != null) {
            try {
                TODO("Encrypt content to estimate number of messages")
//                this.messageCoder.encryptContent(ImageSelectionWithParameters(imageUri, this.quality, this.scaleFactor))
//                this.n_messages = this.messageCoder.countMessagesNeeded()
                val over_warn_limit = this.n_messages > Constants.WARN_MESSAGES
                val over_paste_limit = this.n_messages > Constants.PASTE_MESSAGE_LIMIT
                val n_messages_text = MessageFormat.format("Approximately {0} messages required", this.n_messages)
                Log.d(TAG, n_messages_text)
                binding.tvMessageCount.apply {
                    setText(n_messages_text)
//                    setTextColor(this.messageCountTextColor)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Log.e(TAG, "Problem updating message count!")
            }
        } else {
            binding.tvMessageCount.text = ""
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
        if (resultCode == Activity.RESULT_OK) {
            if (requestCode == SELECT_IMAGE) {
                imageUri = data?.data
                updatePreview()
                this.updateMessageCountEstimate()
            }
        }
    }

    fun cleanUpAndHideImage() {
        binding.imageView.setImageResource(0)
        binding.tvImageCaption.visibility = View.INVISIBLE
        imageUri = null
        updateMessageCountEstimate()
        maybeUpdateSelectButton()
    }

    class ShoutImageSelection(var imageUri: Uri?, var quality: Int, var scaleFactor: Float)

    companion object {
        private const val SELECT_IMAGE = 100
    }
}
