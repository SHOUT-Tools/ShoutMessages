package org.fossify.messages.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.view.WindowManager
import com.google.gson.Gson
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityNewShoutRelationshipBinding
import org.fossify.messages.extensions.encryptionUtils
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.handshakeUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.outgoingShoutUtils
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.IS_SHOUT_CONVERSATION
import org.gisa.shout.models.ShoutRelationship
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import java.security.KeyPair
import java.security.PrivateKey

// TODO: Get thread IDs reliably from Conversation entity.
// TODO: Store private key in keystore.

class NewShoutRelationshipActivity : SimpleActivity() {

    private val binding:ActivityNewShoutRelationshipBinding by viewBinding(ActivityNewShoutRelationshipBinding::inflate)
    private lateinit var phoneNumber:String
    private lateinit var name:String
    private lateinit var outgoingHandshakeUtils: OutgoingHandshakeUtils
    private var newKeyPair: KeyPair? = null


    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        title = getString(R.string.new_shout_relationship)

        outgoingHandshakeUtils = applicationContext.outgoingHandshakeUtils

        updateMaterialActivityViews(
            mainCoordinatorLayout = binding.newShoutRelationshipCoordinator,
            nestedView = binding.newShoutRelationshipHolder,
            useTransparentNavigation = true,
            useTopSearchMenu = false
        )

        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        stashIncomingExtras()
        setupKeyPair()
        setupUI()
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newShoutRelationshipToolbar, NavigationIcon.Arrow)
    }

    private fun setupKeyPair() {
        this.newKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()
        if (newKeyPair == null) { throw Error("Could not generate a key pair") }
    }

    private fun setupUI() {
        val textOfPublicKey = Base64.encodeToString(newKeyPair!!.public.encoded, 0)
        binding.textViewCode.setText(textOfPublicKey)
        binding.buttonBeginConversation.setOnClickListener {
            onClickBeginConversation()
        }
    }

    private fun stashIncomingExtras() {
        try {
            val intent = getIntent()
            name = intent.getStringExtra(THREAD_TITLE).toString()
            phoneNumber = intent.getStringExtra(THREAD_NUMBER).toString()
        }
        catch ( e:Exception) {
            print("Exception: Did not receive phone number with which to create new Shout encryption relationship")
        }
    }

    private fun onClickBeginConversation() {
//        insertShoutRelationshipInDB()
        launchNextActivity(phoneNumber, name)
    }

    private fun getThreadId(): ThreadId {
        val threadId = getThreadId(phoneNumber.split(";").toSet())  // TODO: Check that we assign thread IDs consistently
        return threadId
    }

    private fun launchNextActivity(phoneNumber: String, name: String, body: String = "") {
        hideKeyboard()
        val numbers = phoneNumber.split(";").toSet()
        val number = if (numbers.size == 1) phoneNumber else Gson().toJson(numbers)

        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, getThreadId(numbers))
            putExtra(THREAD_TITLE, name)
            putExtra(THREAD_TEXT, body.ifEmpty { intent.getStringExtra(Intent.EXTRA_TEXT) })
            putExtra(THREAD_NUMBER, number)
            putExtra(IS_SHOUT_CONVERSATION, true)

            if (intent.action == Intent.ACTION_SEND && intent.extras?.containsKey(Intent.EXTRA_STREAM) == true) {
                val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                putExtra(THREAD_ATTACHMENT_URI, uri?.toString())
            } else if (intent.action == Intent.ACTION_SEND_MULTIPLE && intent.extras?.containsKey(
                    Intent.EXTRA_STREAM
                ) == true
            ) {
                val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                putExtra(THREAD_ATTACHMENT_URIS, uris)
            }

            startActivity(this)
        }
    }


}
