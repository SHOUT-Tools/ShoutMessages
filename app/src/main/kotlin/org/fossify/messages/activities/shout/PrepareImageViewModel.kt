package org.fossify.messages.activities.shout

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel

class PrepareImageViewModel: ViewModel() {
    var imageUri: Uri? = null
    var quality: Int = 50
    var scaleFactor: Float = 1.0f
    var bmpImagePreview: Bitmap? = null
    var numMessages: Int = 0

    fun clearImage() {
        imageUri = null
    }
}
