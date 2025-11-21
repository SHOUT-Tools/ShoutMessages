package org.fossify.messages.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.core.view.isVisible
import com.google.gson.Gson
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityNewShoutRelationshipBinding
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.IS_SHOUT_CONVERSATION
import org.gisa.shout.models.ShoutRelationship
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent
import org.gisa.shout.services.session.ShoutHandshakeMessage
import org.greenrobot.eventbus.Subscribe
import java.security.PublicKey
import java.util.UUID

class InviteSomeoneToShoutActivity : SimpleActivity() {

    private val binding:ActivityNewShoutRelationshipBinding by viewBinding(ActivityNewShoutRelationshipBinding::inflate)
    private lateinit var phoneNumber:String
    private lateinit var name:String
    private lateinit var outgoingHandshakeUtils: OutgoingHandshakeUtils

    private var handshakeHasBegun = false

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
        setupUI()
        beginShoutRelationship()
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newShoutRelationshipToolbar, NavigationIcon.Arrow)
    }


    private fun setupUI() {
        binding.buttonBeginConversation.isVisible = false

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
            print("Exception: Did not receive phone number needed to create new Shout encryption relationship")
        }
    }

    private fun beginShoutRelationship() {
        if (handshakeHasBegun) {
            return
        }
        handshakeHasBegun = true

        val newThreadId = issueThreadId(phoneNumber)

        ShoutRelationship.beginRelationshipWithContact(applicationContext, newThreadId)
    }

    @Subscribe
    private fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent) {
        // TODO: For demo purposes this will automatically succeed and set message key.
        // TODO: Final logic for a real incoming message

        when(event) {
            is ShoutHandshakeEvent.IncomingHandshakeEvent -> {
                val action = event.action

                when(action) {
                    is ShoutHandshakeMessage.InvitationToSession -> {
                        // TODO for final logic
                    }
                    is ShoutHandshakeMessage.BeginningPublicKeyExchange -> {
                        // TODO: Handle key agreement
                    }
                    is ShoutHandshakeMessage.ReciprocatingWithOwnPublicKey -> {}
                        // TODO: Handle key completion
                }
            }
            is ShoutHandshakeEvent.OutgoingHandshakeEvent -> {
                return
            }
        }

    }

    private fun onClickBeginConversation() {
        launchNextActivity(phoneNumber, name)
    }

    private fun issueThreadId(phoneNumber: String): ThreadId {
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
