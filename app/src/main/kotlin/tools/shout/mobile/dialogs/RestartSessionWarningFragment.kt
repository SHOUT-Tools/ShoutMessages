package tools.shout.mobile.dialogs

import android.app.AlertDialog
import android.app.Dialog
import android.os.Bundle
import androidx.fragment.app.DialogFragment
import tools.shout.mobile.models.SecureSessionId

class RestartSessionWarningFragment: DialogFragment() {

    var name: String? = null
    var sessionId: SecureSessionId? = null
    lateinit var buttonAction: (SecureSessionId) -> Unit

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

