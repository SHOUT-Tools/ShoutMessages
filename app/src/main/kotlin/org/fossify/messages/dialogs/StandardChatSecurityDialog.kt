package org.fossify.messages.dialogs

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.doOnLayout
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.databinding.DialogStandardChatSecurityBinding

class StandardChatSecurityDialog(
    activity: ThreadActivity,
    private val container: ViewGroup,
    private val toolbar: View,
    onStartSecureChat: () -> Unit
) {
    private val root: View
    private val horizontalMargin =
        activity.resources.getDimensionPixelSize(org.fossify.commons.R.dimen.activity_margin)

    init {
        val binding = DialogStandardChatSecurityBinding.inflate(activity.layoutInflater)
        root = binding.root
        binding.startSecureChatButton.setOnClickListener {
            dismiss()
            onStartSecureChat()
        }
        binding.closeSecurityDialogButton.setOnClickListener {
            dismiss()
        }
    }

    fun show() {
        toolbar.doOnLayout {
            if (root.parent == null) {
                container.addView(
                    root,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP
                    ).apply {
                        topMargin = toolbar.bottom - container.paddingTop
                        marginStart = horizontalMargin
                        marginEnd = horizontalMargin
                    }
                )
            }
        }
    }

    private fun dismiss() {
        container.removeView(root)
    }
}
