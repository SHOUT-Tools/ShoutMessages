package tools.shout.mobile.dialogs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.fossify.messages.databinding.DialogChooseHowToChatBinding

class BottomSheetChooseChat : BottomSheetDialogFragment() {
    private var _binding: DialogChooseHowToChatBinding? = null
    private val binding get() = _binding!!

    var onSecureChat: (() -> Unit)? = null
    var onStandardChat: (() -> Unit)? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogChooseHowToChatBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.chooseChatSecureItem.setOnClickListener {
            onSecureChat?.invoke()
            dismiss()
        }

        binding.chooseChatStandardItem.setOnClickListener {
            onStandardChat?.invoke()
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
