package org.fossify.messages.activities.shout

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import com.google.gson.Gson
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.databinding.ActivityAcceptShoutInvitationBinding
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutSessionsDb
import org.fossify.messages.helpers.IS_SHOUT_CONVERSATION
import org.fossify.messages.helpers.SESSION_ID_EXTRA
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.models.shout.ThreadId
import org.gisa.shout.Constants.EXTRA_SENDER
import org.gisa.shout.models.ShoutInviteAcceptanceState
import org.gisa.shout.models.ShoutSessionId
import org.gisa.shout.services.content.handlers.HandshakeBus
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import java.security.PublicKey
import java.util.UUID
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch



class AcceptShoutInvitationActivity : SimpleActivity(), HandshakeActivity {

    private val binding: ActivityAcceptShoutInvitationBinding by viewBinding(ActivityAcceptShoutInvitationBinding::inflate)
    private val viewModel: AcceptShoutInvitationViewModel by viewModels()

    private lateinit var outgoingHandshakeUtils: OutgoingHandshakeUtils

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

        HandshakeBus.bus.register(this)

        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)

        setupInitialStateFromExtras()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect {
                    // TODO: Update UI. The actual state enum will be handled in the viewmodel because that's business logic.
                    setHeadlineText(it.headlineText)
                    setBodyText(it.bodyText)
                    setHandshakeButtonState(it.buttonState)
                    // TODO: Set up handlers that fire off 1. your public key acceptance message, 2. verification step
                }
            }
        }

        setupUI()
    }

    override fun onStart() {
        super.onStart()
    }

    override fun onStop() {
        super.onStop()
        HandshakeBus.bus.unregister(this)
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newShoutRelationshipToolbar, NavigationIcon.Arrow)
        setupUI()
    }


    private fun setupUI() {

    }

    override fun setHeadlineText(text: String) {
        binding.textViewHeadline.text = text
    }

    override fun setBodyText(text: String) {
        binding.textViewBody.text = text

    }

    override fun setHandshakeButtonState(isVisible: Boolean, handler: () -> Unit) {
        TODO("Not yet implemented")
    }

    // END: End text views


    private fun setButtonLabel(newText: String) {
        binding.actionButton.text = newText
    }

    // Mark: Show/hide UI components


    private fun buttonBecomesSendInviteButton() {
        setButtonLabel("Send invite")
        binding.actionButton.setOnClickListener {
            launchSendInviteSMS()
        }
    }

    private fun buttonBecomesSendReciprocationButton() {
        setButtonLabel("Send our code")
        binding.actionButton.setOnClickListener {
            launchSendReciprocatingPublicKeySMS()
        }
    }

    private fun buttonBecomesBeginVerificationButton() {
        setButtonLabel("Begin verification")
        binding.actionButton.setOnClickListener {
            launchBeginVerification()
        }
    }

    private fun buttonBecomesLaunchChat() {
        setButtonLabel("Yes, the numbers match. Begin chat.")
        binding.actionButton.setOnClickListener {
            launchChat()
        }
    }

    // End: Show/hide UI components

    private fun setupUIreadyToSendInvite() {
        binding.textViewHeadline.text = "Ready to send invitation."
        buttonBecomesSendInviteButton()
    }

    private fun setupUIinviteSent() {

    }

    private fun setupUIreadyToReciprocateWithPublicKey() {

    }

    private fun setupUIprototypeHandshakeEstablished() {
        print("Warning: This is a prototype and we don't have the final handshake")
    }

    private fun setupUIfullhandshakeEstablished() {
        // TODO.
    }

    private fun setupUIerrorStateInvite() {
        // TODO. Set up error message.
    }

    private fun setupUIForHandshakeIsComplete() {
        buttonBecomesBeginVerificationButton()
        setBodyText("The handshake is complete. Just one more step to make sure the connection is authentic.")
    }



    // TODO: Handle situation where we have returned to an ongoing handshake?
    private fun setupInitialStateFromExtras() {
        try {
            intent.apply {
                val name = getStringExtra(EXTRA_SENDER).toString()
                val phoneNumber = getStringExtra(EXTRA_PHONE_NUMBER).toString()
                val sessionId = getLongExtra(SESSION_ID_EXTRA, -1)

                viewModel.setupFromExtras(name, phoneNumber, sessionId, invitationHash, applicationContext)
            }
        } catch (e: Exception) {
            print("Exception: Did not receive phone number needed to create new Shout encryption relationship")
        }
    }


    private fun sendPublicKey(sessionId: ShoutSessionId) {
        val handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.ACCEPT_INVITATION_AND_OFFER_PUBLIC_KEY, sessionId, phoneNumber)
        outgoingHandshakeUtils.dispatchHandshakeAction(handshakeEvent)
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent) {
        viewModel.handleIncomingHandshakeStep(event)                // Fire off responses, then trigger a UI update.
    }

    private fun takeCareOfKeyAgreement(remotePublicKey: PublicKey, remoteSessionID: UUID, sessionId: ShoutSessionId) {
        val localPrivateKey = securePrefs.getLongtermPrivatekeyForConvo(sessionId)
        val sharedMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(localPrivateKey, remotePublicKey)
            ?: throw Exception("No shared message key was arrived at.")

        // TODO: This is for demo purposes only
        print("*** Shared message key: $sharedMessageKey")

        if (sharedMessageKey != null) {
            securePrefs.putLatestMessageKey(sharedMessageKey, sessionId)
            stashSessionId(remoteSessionID.toString(), sessionId)
        }

    }

    private fun stashSessionId(remoteSessionId: String, sessionId: ShoutSessionId) {
        ensureBackgroundThread {
            val recentlyCreatedShoutRelationship =
                this.shoutSessionsDb.getShoutSessionWithThreadId(sessionId)
                    ?: throw Exception("Couldn't look up Shout relationship we needed to store remote session ID in")
            if (recentlyCreatedShoutRelationship.remoteSessionUuid != null) {
                print("Warning: There was already a remote session ID in place when we went to stash one. Something's not right")
            }

            recentlyCreatedShoutRelationship.remoteSessionUuid == remoteSessionId
            this@InviteToShoutActivity.shoutSessionsDb.insertOrUpdate(
                recentlyCreatedShoutRelationship
            )
        }
    }

    private fun onClickBeginVerification() {
        setHeadlineText("Verification")
        setBodyText("One last step. To make sure the connection is authentic, get in touch with your contact and make sure you can both see the same number.")
        binding.textViewVerificationCode.visibility = View.VISIBLE
        buttonBecomesLaunchChat()

    }

    private fun onClickBeginConversation() {
        launchNextActivity(phoneNumber, name)
    }

    private fun issueTemporaryThreadId(phoneNumber: String): ThreadId {
        return 1L
//        val threadId = getThreadId(phoneNumber.split(";").toSet())  // TODO: Check that we assign thread IDs consistently
//        return threadId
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

    fun getShoutInviteState(): ShoutInviteAcceptanceState {
        return session?.getLocalInviteeState() ?: throw Error("Trouble getting invite acceptance state")
    }

    // MARK: Launch button actions
    // TODO: Any flow to and from the real chat screen to comply with Google Play rules. This could even be toggle-able.

    fun launchSendInviteSMS() {
        if (sendingInProgress) { return }

        sendingInProgress = true

        TODO("Launch invite SMS not setup yet.")
//        withContext(Dispatchers.IO) {
//            outgoingHandshakeUtils.invite(phoneNumber)
//        }
//
//        sendingInProgress = false
    }



    fun launchBeginVerification() {

    }

    fun launchChat() {

    }
    // END: Launch button actions

}
