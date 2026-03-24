package org.gisa.shout.dialogs

import android.app.AlertDialog
import android.app.Dialog
import android.os.Bundle
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.fossify.messages.extensions.shoutSessionsDb
import org.gisa.shout.models.ShoutSessionId

class RestartSessionWarningFragment: DialogFragment() {

    var name: String? = null
    var sessionId: ShoutSessionId? = null
    lateinit var buttonAction: (ShoutSessionId) -> Unit

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val warningText = warningText(name ?: "this user")

        return requireActivity().let {
            val builder = AlertDialog.Builder(it)
            builder.setMessage(warningText)
                .setPositiveButton("Start fresh chat") { dialog, id ->
                    sessionId?.also {
                        buttonAction(it)
                    }
                }
                .setCancelable(true)

            builder.create()

        } ?: throw IllegalStateException("Activity cannot be null.")
    }

    private fun warningText(name: String): String {
        return "Are you sure you want to restart your secure chat with $name?"
    }




}

