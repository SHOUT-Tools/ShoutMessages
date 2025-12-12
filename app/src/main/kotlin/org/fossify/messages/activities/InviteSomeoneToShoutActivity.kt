package org.fossify.messages.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import androidx.core.view.isVisible
import com.google.gson.Gson
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityNewShoutRelationshipBinding
import org.fossify.messages.extensions.demoUtils
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.extensions.shoutRelationshipsDB
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.IS_SHOUT_CONVERSATION
import org.gisa.shout.Constants
import org.gisa.shout.models.ShoutSession
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.content.handlers.HandshakeBus
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import org.gisa.shout.services.content.handlers.ShoutHandshakeCode
import org.gisa.shout.services.content.handlers.ShoutHandshakeEvent
import org.gisa.shout.services.session.ShoutHandshakeMessage
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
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

        HandshakeBus.bus.register(this)

        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        stashIncomingExtras()
        setupUI()
        beginShoutSession()
    }

    override fun onStart() {
        super.onStart()
        Log.d("EVENTBUS_DEBUG", "REGISTERING subscriber: $this")
        Log.d("EVENTBUS_DEBUG", "Using HandshakeBus instance: ${System.identityHashCode(HandshakeBus.bus)}")

    }

    override fun onStop() {
        super.onStop()
        HandshakeBus.bus.unregister(this)
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newShoutRelationshipToolbar, NavigationIcon.Arrow)
    }

    private fun setupUI() {
        binding.buttonBeginVerification.isVisible = false
        binding.viewActivityIndicator.isVisible = true

        binding.buttonBeginVerification.setOnClickListener {
            onClickBeginVerification()
        }
    }

    private fun setupUIForHandshakeIsComplete() {
        binding.buttonBeginVerification.isVisible = true
        binding.viewActivityIndicator.isVisible = false
        setStatusText("The handshake is complete. Just one more step to make sure the connection is authentic.")
    }

    private fun setHeadline(text: String) {
        binding.textViewHeadline.text = text
    }

    private fun setStatusText(text: String) {
        binding.textViewSubheadline.text = text

    }

    private fun stashIncomingExtras() {
        try {
            val intent = getIntent()
            name = intent.getStringExtra(THREAD_TITLE).toString()
            phoneNumber = intent.getStringExtra(THREAD_NUMBER).toString()
        }
        catch (e:Exception) {
            print("Exception: Did not receive phone number needed to create new Shout encryption relationship")
        }
    }

    private fun beginShoutSession() {
        if (handshakeHasBegun) {
            return
        }
        handshakeHasBegun = true

        // TODO: Because we won't know the true thread ID until we have sent or received an SMS message, we need to assign that to the Relationship later
        // and to meanwhile work towards a different bookkeeping system for encryption relying on Shout Relationship session ID rather than Threads.
        // Right now this is for demo purposes only.

        val newThreadId = issueTemporaryThreadId(phoneNumber)

        ShoutSession.beginSessionWithContact(applicationContext, newThreadId, phoneNumber)

        sendInvitationToShout(newThreadId)
    }

    private fun sendInvitationToShout(threadId: ThreadId) {
        val handshakeEvent = ShoutHandshakeEvent.OutgoingHandshakeEvent(ShoutHandshakeCode.INVITE_TO_SHOUT, threadId, phoneNumber)
        outgoingHandshakeUtils.dispatchHandshakeAction(handshakeEvent)

        if (Constants.DEMO_VIDEO_MODE) {
            print("*** WARNING: Shout is in demo mode. ***")

            ensureBackgroundThread {
                demoUtils.pretendWeFinishShakingHands(threadId)
            }

        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun handleIncomingHandshakeStep(event: ShoutHandshakeEvent) {
        // TODO: Final logic for a real incoming message

        when(event) {
            is ShoutHandshakeEvent.IncomingHandshakeEvent -> {
                val threadId = event.threadId

                when(val action = event.action) {
                    is ShoutHandshakeMessage.InvitationToSession -> {
                        TODO("Accepting an incoming invite still needs to be implemented")
                    }
                    is ShoutHandshakeMessage.AcceptInvitationAndSharePublicKey -> {
                        val remotePublicKey = action.publicKey
                        val remoteSessionId = action.sessionId

                        takeCareOfKeyAgreement(remotePublicKey, remoteSessionId, threadId)

                        setupUIForHandshakeIsComplete()

                    }
                    is ShoutHandshakeMessage.ReciprocatingWithOwnPublicKey -> {
                        TODO("Reciprocating in the Bob role is not yet implemented.")
                    }
                    is ShoutHandshakeMessage.DemoMockProgress -> {
                        setStatusText(action.text)
                    }
                    is ShoutHandshakeMessage.DemoMockResolution -> {
                        setupUIForHandshakeIsComplete()
                    }
                }
            }
            is ShoutHandshakeEvent.OutgoingHandshakeEvent -> {
                return
            }
        }
    }

    private fun takeCareOfKeyAgreement(remotePublicKey: PublicKey, remoteSessionID: UUID, threadId: ThreadId) {
        val localPrivateKey = securePrefs.getLongtermPrivatekeyForConvo(threadId)
        val sharedMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(localPrivateKey, remotePublicKey)
            ?: throw Exception("No shared message key was arrived at.")

        // TODO: This is for demo purposes only
        print("*** Shared message key: $sharedMessageKey")

        if (sharedMessageKey != null) {
            securePrefs.putLatestMessageKey(sharedMessageKey, threadId)
            stashSessionId(remoteSessionID.toString(), threadId)
        }

    }

    private fun stashSessionId(remoteSessionId: String, threadId: ThreadId) {
        ensureBackgroundThread {
            val recentlyCreatedShoutRelationship = shoutRelationshipsDB.getShoutRelationshipForConversation(threadId)
                ?: throw Exception("Couldn't look up Shout relationship we needed to store remote session ID in")
            if (recentlyCreatedShoutRelationship.remoteSessionId != null) {
                print("Warning: There was already a remote session ID in place when we went to stash one. Something's not right")
            }

            recentlyCreatedShoutRelationship.remoteSessionId == remoteSessionId
            shoutRelationshipsDB.insertOrUpdate(recentlyCreatedShoutRelationship)
        }
    }

    private fun onClickBeginVerification() {
        setHeadline("Verification")
        setStatusText("One last step. To make sure the connection is authentic, get in touch with your contact and make sure you can both see the same number.")
        binding.buttonBeginVerification.visibility = View.GONE
        binding.buttonProceedToConversation.visibility = View.VISIBLE
        binding.textViewVerificationCode.visibility = View.VISIBLE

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


}
