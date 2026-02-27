package org.gisa.shout.dialogs

import android.app.AlertDialog
import android.app.Dialog
import android.os.Bundle
import androidx.fragment.app.DialogFragment

class HandshakeCancellationWarningFragment: DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val warning = getWarning()

        return requireActivity().let {
            val builder = AlertDialog.Builder(it)
            builder.setMessage(warning)
                .setCancelable(true)
                .setPositiveButton("Yes, I want to go back") { dialog, id ->
                    goAheadAndCancelHandshake()
                }
                .setNegativeButton("No, I want to invite") { dialog, id ->
                    dismiss()
                }
            builder.create()

        } ?: throw IllegalStateException("Activity cannot be null.")
    }

    private fun getWarning(): String {
        return "Are you sure you want to cancel this secure chat?"
    }

    private fun goAheadAndCancelHandshake() {
        dismiss()

        // 2. Trigger the back button on the activity
        requireActivity().finish()
    }
}
