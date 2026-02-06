package org.fossify.messages.activities.shout

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.net.Uri
import android.os.Bundle
import com.google.gson.Gson
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.outgoingHandshakeUtils
import org.fossify.messages.helpers.SESSION_ID_EXTRA
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.gisa.shout.Constants.EXTRA_SENDER
import org.gisa.shout.services.content.handlers.HandshakeBus
import org.gisa.shout.services.content.handlers.OutgoingHandshakeUtils
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.isVisible
import org.fossify.messages.databinding.ActivityHandshakeBinding
import org.gisa.shout.Constants.IS_SHOUT_CONVERSATION


class AcceptShoutInvitationActivity : SimpleActivity(), HandshakeActivity {


    private val binding: ActivityHandshakeBinding by viewBinding(ActivityHandshakeBinding::inflate)
    override val viewModel: AcceptShoutInvitationViewModel by viewModels()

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


        setupExtras()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect {
                    // TODO: Update UI. The actual state enum will be handled in the viewmodel because that's business logic.
                    binding.textViewHeadline.text = it.headline
                    binding.textViewBody.text = it.blurb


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
        binding.beginButton.text = "Accept invitation"
    }

    override fun setupExtras() {
        try {
            intent.apply {
                val name = getStringExtra(EXTRA_SENDER).toString()
                val phoneNumber = getStringExtra(EXTRA_PHONE_NUMBER).toString()
                val sessionId = getLongExtra(SESSION_ID_EXTRA, -1)

                viewModel.setupFromExtras(name, phoneNumber, sessionId, applicationContext)
            }
        } catch (e: Exception) {
            print("Exception: Did not receive phone number needed to create new Shout encryption relationship")
        }
    }

    override fun setupButtons() {
        binding.beginButton.apply {
            isVisible = true
            setOnClickListener {
                buttonBeginHandshakeAction()
            }
        }

        binding.finishedButton.apply {
            isVisible = false
            setOnClickListener {
                buttonAllFinishedAction()
            }
        }
    }


    override val buttonBeginHandshakeAction: () -> Unit = {

    }
    override val buttonAllFinishedAction: () -> Unit = {
        onFinishedHandshake()
    }


    override fun onFinishedHandshake() {
        TODO("Not yet implemented, go to next activity")
    }


    // New intent

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {

        // Process the intent data
        val data = intent.getStringExtra("user_data")
        // Do something with the data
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
