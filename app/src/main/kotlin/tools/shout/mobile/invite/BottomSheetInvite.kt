package tools.shout.mobile.invite

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.R
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.fossify.messages.databinding.BottomSheetInviteBinding
import tools.shout.mobile.Constants

class BottomSheetInvite : BottomSheetDialogFragment() {
    private var _binding: BottomSheetInviteBinding? = null
    private val binding get() = _binding!!

    var contactName: String = ""
    var inviteHandler: ((String) -> Unit)? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setOnShowListener {
            val bottomSheet = dialog.findViewById<View>(R.id.design_bottom_sheet)
            bottomSheet?.setBackgroundResource(android.R.color.transparent)
        }
        return dialog
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetInviteBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.inviteSubheadline.text = "Do you want to invite $contactName to join you on Shout Messages?"
        binding.inviteMessage.setText("Let's chat on Shout Messages. ${Constants.WEBSITE_URL}")

        binding.buttonInvite.setOnClickListener {
            val message = binding.inviteMessage.text.toString()
            inviteHandler?.invoke(message)
            dismiss()
        }

        binding.buttonCancel.setOnClickListener {
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

}
