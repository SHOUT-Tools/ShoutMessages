package org.gisa.shout.dialogs

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.fossify.messages.databinding.BottomSheetDefaultSmsBinding

class DefaultSmsBottomSheet: BottomSheetDialogFragment() {

    private var _binding: BottomSheetDefaultSmsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
        ): View {

        _binding = BottomSheetDefaultSmsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.buttonSetSms.setOnClickListener {
            onPressSetSMS()
        }

    }

    private fun onPressSetSMS() {

    }
}
