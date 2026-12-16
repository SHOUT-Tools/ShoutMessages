package org.fossify.messages.dialogs

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.WindowManager
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.databinding.DialogStandardChatSecurityBinding

class StandardChatSecurityDialog(
    activity: ThreadActivity,
    onStartSecureChat: () -> Unit
) : Dialog(activity) {
    init {
        val binding = DialogStandardChatSecurityBinding.inflate(activity.layoutInflater)
        setContentView(binding.root)
        setCancelable(true)
        binding.startSecureChatButton.setOnClickListener {
            dismiss()
            onStartSecureChat()
        }
    }

    override fun show() {
        super.show()
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.TOP)
            setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
            )
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply {
                dimAmount = 0.2f
            }
        }
    }
}
