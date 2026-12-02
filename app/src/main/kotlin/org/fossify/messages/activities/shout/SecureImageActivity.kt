package org.fossify.messages.activities.shout

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.R
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.messages.BuildConfig
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivitySecureImageBinding
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import tools.shout.mobile.Constants.EXTRA_CHAT_PARTNER_NAME
import tools.shout.mobile.Constants.EXTRA_SHOUT_ATTACHMENT_ID
import tools.shout.mobile.models.SecureAttachment
import java.io.File
import java.io.FileOutputStream

class SecureImageActivity : SimpleActivity() {
    private val binding by viewBinding(ActivitySecureImageBinding::inflate)
    private lateinit var shoutAttachmentsDb: ShoutAttachmentsDao
    private var attachment: SecureAttachment? = null

    private val saveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("image/*")) { uri ->
        uri?.let { saveToUri(it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shoutAttachmentsDb = applicationContext.shoutAttachmentsDb
        setContentView(binding.root)
        temporaryFixForEdges()
        setupImage()
        setupButtons()
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.toolbar, NavigationIcon.Arrow)
        setupToolbarColors()
        updateStatusbarColor(Color.BLACK)

        val senderName = intent.getStringExtra(EXTRA_CHAT_PARTNER_NAME) ?: "Secure Image"
        binding.toolbar.title = senderName
        binding.toolbar.setTitleTextColor(Color.WHITE)
    }

    private fun setupToolbarColors() {
        binding.toolbar.apply {
            setBackgroundColor(Color.BLACK)
            setTitleTextColor(Color.WHITE)
            
            setNavigationIcon(org.fossify.messages.R.drawable.ic_arrow_back)
            navigationIcon?.let { icon ->
                val wrappedIcon = DrawableCompat.wrap(icon).mutate()
                DrawableCompat.setTint(wrappedIcon, Color.WHITE)
                binding.toolbar.navigationIcon = wrappedIcon
            }

            overflowIcon?.let { icon ->
                val wrappedIcon = DrawableCompat.wrap(icon).mutate()
                DrawableCompat.setTint(wrappedIcon, Color.WHITE)
                overflowIcon = wrappedIcon
            }
        }
    }

    private fun setupButtons() {
        binding.toolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.buttonShare.setOnClickListener {
            shareImage()
        }

        binding.buttonSave.setOnClickListener {
            saveImage()
        }
    }

    private fun shareImage() {
        val currentAttachment = attachment ?: return
        lifecycleScope.launch {
            try {
                val intent = withContext(Dispatchers.IO) {
                    val cachePath = File(cacheDir, "attachments")
                    cachePath.mkdirs()
                    val file = File(cachePath, currentAttachment.filename)
                    val fileOutputStream = FileOutputStream(file)
                    fileOutputStream.write(currentAttachment.bytes)
                    fileOutputStream.close()

                    val uri = FileProvider.getUriForFile(this@SecureImageActivity, "${BuildConfig.APPLICATION_ID}.provider", file)
                    Intent(Intent.ACTION_SEND).apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        setDataAndType(uri, currentAttachment.mimetype)
                        putExtra(Intent.EXTRA_STREAM, uri)
                        type = currentAttachment.mimetype
                    }
                }
                startActivity(Intent.createChooser(intent, "Share Image"))
            } catch (e: Exception) {
                showErrorToast(e)
            }
        }
    }

    private fun saveImage() {
        val currentAttachment = attachment ?: return
        saveLauncher.launch(currentAttachment.filename)
    }

    private fun saveToUri(uri: Uri) {
        val currentAttachment = attachment ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(currentAttachment.bytes)
                }
                withContext(Dispatchers.Main) {
                    toast(R.string.file_saved)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    showErrorToast(e)
                }
            }
        }
    }

    private fun setupImage() {
        val id = getAttachmentFromExtra() ?: throw Exception("Could not get image ID")
        setupAttachmentFromId(id)
    }

    private fun getAttachmentFromExtra(): Long? {
        val id = intent.getLongExtra(EXTRA_SHOUT_ATTACHMENT_ID, -1)
        if (id < 0) { throw Exception("Could not get valid shout attachment ID") }
        return id
    }

    private fun setupAttachmentFromId(id: Long) {
        lifecycleScope.launch(Dispatchers.IO) {
            val attachmentResult = shoutAttachmentsDb.getAttachmentWithId(id) ?: throw Exception("Could not get Shout attachment")
            attachment = attachmentResult
            val bitmap = BitmapFactory.decodeByteArray(attachmentResult.bytes, 0, attachmentResult.bytes.size)
            withContext(Dispatchers.Main) {
                binding.image.setImageBitmap(bitmap)
            }
        }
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
