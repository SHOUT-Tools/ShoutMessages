package org.gisa.shout.dialogs

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Telephony
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.commons.extensions.openNotificationSettings
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.PERMISSION_READ_SMS
import org.fossify.commons.helpers.PERMISSION_SEND_SMS
import org.fossify.commons.helpers.isQPlus
import org.fossify.messages.activities.MAKE_DEFAULT_APP_REQUEST
import org.fossify.messages.databinding.BottomSheetDefaultSmsBinding
import org.greenrobot.eventbus.EventBus

class BottomSheetSmsDefault(val completionHandler: () -> Unit): BottomSheetDialogFragment() {

    private var _binding: BottomSheetDefaultSmsBinding? = null
    private val binding get() = _binding!!

    private val roleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onDefaultHasBeenSet() // Execute the success logic (e.g., askPermissions)
            dismiss()
        } else {
            // If the user cancels or fails, finish the host activity
            activity?.finish()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetDefaultSmsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Assign the intent logic to the click handler
        binding.buttonSetSms.setOnClickListener {
            val intent = if (isQPlus()) {
                val roleManager = requireContext().getSystemService(RoleManager::class.java)
                roleManager?.createRequestRoleIntent(RoleManager.ROLE_SMS)
            } else {
                Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).apply {
                    putExtra(Telephony.Sms.Intents.EXTRA_PACKAGE_NAME, requireContext().packageName)
                }
            }

            if (intent != null) {
                roleRequestLauncher.launch(intent)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }


    private fun onDefaultHasBeenSet() {
        completionHandler()
        dismiss()
    }

}
