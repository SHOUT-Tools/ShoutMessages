package tools.shout.mobile.dialogs

import android.app.AlertDialog
import android.app.Dialog
import android.os.Bundle
import androidx.fragment.app.DialogFragment

class SecurityWarningAlphaFragment: DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val disclaimer = getDisclaimer()

        return requireActivity().let {
            val builder = AlertDialog.Builder(it)
            builder.setMessage(disclaimer)
                .setNeutralButton("OK, I understand") { dialog, id ->
                    // Starts the app
                }
            builder.create()

        } ?: throw IllegalStateException("Activity cannot be null.")
    }

    private fun getDisclaimer(): String {
        return "Please be aware this project is currently in public alpha. We take security seriously, and we recommend not using this in production till we have conducted a full penetration test. This is scheduled at the start of 2026. Features and APIs may change."
    }
}
