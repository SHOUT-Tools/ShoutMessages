package org.fossify.messages.activities.shout

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.extensions.viewBinding
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivitySecureImageBinding
import org.fossify.messages.extensions.shoutAttachmentsDb
import org.fossify.messages.interfaces.ShoutAttachmentsDao
import tools.shout.mobile.Constants.EXTRA_SHOUT_ATTACHMENT_ID

class SecureImageActivity : SimpleActivity() {
    private val binding by viewBinding(ActivitySecureImageBinding::inflate)
    private lateinit var shoutAttachmentsDb: ShoutAttachmentsDao

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shoutAttachmentsDb = applicationContext.shoutAttachmentsDb
        setContentView(binding.root)
        temporaryFixForEdges()
        setupImage()
    }

    private fun setupImage() {
        val id = getAttachmentFromExtra() ?: throw Exception("Could not get image ID")
        val attachment = setupAttachmentFromId(id)
    }

    private fun getAttachmentFromExtra(): Long? {
        val id = intent.getLongExtra(EXTRA_SHOUT_ATTACHMENT_ID, -1)
        if (id < 0) { throw Exception("Could not get valid shout attachment ID") }
        return id
    }

    private fun setupAttachmentFromId(id: Long) {
        lifecycleScope.launch(Dispatchers.IO) {
            val attachment = shoutAttachmentsDb.getAttachmentWithId(id) ?: throw Exception("Could not get Shout attachment")
            val bitmap = BitmapFactory.decodeByteArray(attachment.bytes, 0, attachment.bytes.size)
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
