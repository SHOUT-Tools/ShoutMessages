package tools.shout.mobile.dialogs

import android.app.Dialog
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.text.HtmlCompat
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.fossify.commons.helpers.isQPlus
import org.fossify.messages.databinding.BottomSheetDefaultSmsBinding

class BottomSheetSmsDefault(): BottomSheetDialogFragment() {
    private var _binding: BottomSheetDefaultSmsBinding? = null
    private val binding get() = _binding!!

    var completionHandler: (() -> Unit)? = null


    private val roleRequestLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        if (hasDefaultSmsRole()) {
            onDefaultHasBeenSet()
            dismiss()
        } else {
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

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog
    {
        val dialog = super.onCreateDialog(savedInstanceState) as BottomSheetDialog
        dialog.setCanceledOnTouchOutside(false)
        return dialog
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.tvExplanation1.text = HtmlCompat.fromHtml(
            getString(org.fossify.messages.R.string.default_sms_bottom_sheet_description),
            HtmlCompat.FROM_HTML_MODE_LEGACY
        )

        binding.buttonSetSms.setOnClickListener {
            if (hasDefaultSmsRole()) {
                onDefaultHasBeenSet()
                return@setOnClickListener
            }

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
        completionHandler?.invoke()
        dismiss()
    }

    private fun hasDefaultSmsRole(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            requireContext().getSystemService(RoleManager::class.java)
                ?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(requireContext()) == requireContext().packageName
        }

}
