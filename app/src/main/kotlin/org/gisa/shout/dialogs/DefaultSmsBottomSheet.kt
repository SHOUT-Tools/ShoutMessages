package org.gisa.shout.dialogs

import android.content.Intent
import android.os.Bundle
import android.provider.Telephony
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.app.ActivityCompat.startActivityForResult
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.fossify.messages.databinding.BottomSheetDefaultSmsBinding

const val MAKE_DEFAULT_APP_REQUEST = 3030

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
        val setSmsAppIntent = Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT)
        setSmsAppIntent.putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, requireContext().packageName)
        startActivityForResult(setSmsAppIntent, MAKE_DEFAULT_APP_REQUEST)
        dismiss()
    }
}
