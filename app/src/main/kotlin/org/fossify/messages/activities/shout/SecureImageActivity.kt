package org.fossify.messages.activities.shout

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
import tools.shout.mobile.Constants.EXTRA_IMAGE_BYTES

class SecureImageActivity : SimpleActivity() {
    private val binding by viewBinding(ActivitySecureImageBinding::inflate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        temporaryFixForEdges()
        setupImage()
    }

    private fun setupImage() {
        val bytes = getBytesFromExtra() ?: throw Exception("Could not get image bytes")

        lifecycleScope.launch(Dispatchers.IO ){
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

            withContext(Dispatchers.Main) {
                binding.image.setImageBitmap(bitmap)
            }
        }
    }

    private fun getBytesFromExtra(): ByteArray? {
        return intent.getByteArrayExtra(EXTRA_IMAGE_BYTES)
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
