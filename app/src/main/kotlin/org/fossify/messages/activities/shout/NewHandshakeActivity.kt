package org.fossify.messages.activities.shout

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.gson.Gson
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.databinding.ActivityHandshakeBinding
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.gisa.shout.Constants.EXTRA_IS_INVITING_PARTY
import org.gisa.shout.Constants.EXTRA_IS_SHOUT
import org.gisa.shout.Constants.EXTRA_SESSION_ID
import org.gisa.shout.dialogs.HandshakeCancellationWarningFragment
import org.gisa.shout.dialogs.SecurityWarningAlphaFragment
import org.gisa.shout.handshake.HandshakeUIEvent
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import kotlin.getValue



class NewHandshakeActivity : SimpleActivity() {

    private val binding: ActivityHandshakeBinding by viewBinding(ActivityHandshakeBinding::inflate)
    val isInvitingParty: Boolean
        get() = viewModel.isInvitingParty == true

    val viewModel: NewHandshakeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        title = getString(R.string.new_shout_relationship)

        updateMaterialActivityViews(
            mainCoordinatorLayout = binding.newShoutRelationshipCoordinator,
            nestedView = binding.newShoutRelationshipHolder,
            useTransparentNavigation = true,
            useTopSearchMenu = false
        )

        setupExtras()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect {
                    if (it.isVerifying) {
                        setupVerificationUI(it)
                    } else {
                        setupHandshakeUI(it)
                    }
                }
            }
        }

//        setupBackButton()

    }

    override fun onStart() {
        super.onStart()
        registerForHandshakeEvents()

    }

    override fun onStop() {
        super.onStop()
        unregisterFromHandshakeEvents()
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newShoutRelationshipToolbar, NavigationIcon.Arrow)

        binding.newShoutRelationshipToolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> {
                onBackPressedDispatcher.onBackPressed() // This triggers your callback
                return true
            }
        }
        return super.onOptionsItemSelected(item)
    }

    private fun registerForHandshakeEvents() {
        EventBus.getDefault().register(this)
    }

    private fun unregisterFromHandshakeEvents() {
        EventBus.getDefault().unregister(this)
    }

    private fun setupHandshakeUI(state: HandshakeUiState) {
        state.apply {
            val proceedButtonText = if (isInvitingParty) { "Send invitation" } else { "Accept invitation" }
            binding.apply {
                proceedButton.text = proceedButtonText

                textViewHeadline.text = headline
                textViewBlurb.text = blurb

                progressBar.progress = progress

                buttonAction?.also { buttonAction ->
                    proceedButton.setOnClickListener {
                        // Either Send Invite or Accept Invitation.
                        buttonAction(applicationContext)
                    }
                }

                if (buttonIsVisible) {
                    proceedButton.visibility = View.VISIBLE
                }
                else {
                    proceedButton.visibility = View.INVISIBLE
                }
            }
        }
    }

    private fun setupVerificationUI(state: HandshakeUiState) {

        val verificationCode = viewModel.getOobConfirmationCode(applicationContext)

        binding.apply {
            newShoutRelationshipHolder.visibility = View.GONE
            verificationHolder.visibility = View.VISIBLE

            binding.verificationTextView.text = verificationCode

            binding.theyMatchButton.setOnClickListener {
                // TODO: We should arrive at the shared secret key here, _after_ the OOB step and not before.
                viewModel.markSessionAsReadyToChat()
                launchChatActivity(viewModel.phoneNumber!!, "")
            }
            binding.theyDontMatchButton.setOnClickListener {

            }
        }
    }

    fun setupExtras() {
        intent.apply {
            val name = getStringExtra(THREAD_TITLE).toString()
            val phoneNumber = getStringExtra(EXTRA_PHONE_NUMBER).toString()
            val sessionIdExtra = getLongExtra(EXTRA_SESSION_ID, -1)
            val isInvitingParty = getBooleanExtra(EXTRA_IS_INVITING_PARTY, true)

            viewModel.setupFromExtras(
                name = name,
                phoneNumber = phoneNumber,
                sessionId = sessionIdExtra,             // For resuming an ongoing handshake
                isInvitingParty = isInvitingParty,
                context = applicationContext
            )
        }
    }

    // New intent
    // TODO: Replace with more reliable event bus

    private fun launchChatActivity(phoneNumber: String, name: String, body: String = "") {
        hideKeyboard()
        val numbers = phoneNumber.split(";").toSet()
        val number = if (numbers.size == 1) phoneNumber else Gson().toJson(numbers)

        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, getThreadId(numbers))
            putExtra(THREAD_TITLE, name)
            putExtra(THREAD_TEXT, body.ifEmpty { intent.getStringExtra(Intent.EXTRA_TEXT) })
            putExtra(THREAD_NUMBER, number)
            putExtra(EXTRA_SESSION_ID, viewModel.session.id)
            putExtra(EXTRA_IS_SHOUT, true)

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
            finish()
            startActivity(this)
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun handleIncomingUIEvent(newEvent: HandshakeUIEvent) {
        print("Handling incoming handshake UI event: ${newEvent.toString()}")
        viewModel.handleIncomingUIEvent(newEvent)
    }

    private fun setupBackButton() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                HandshakeCancellationWarningFragment().show(
                    supportFragmentManager,
                    "CANCELLATION_WARNING_ALPHA_DIALOG"
                )
            }
        })
    }


}
