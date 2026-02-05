package org.fossify.messages.activities.shout

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.gson.Gson
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.databinding.ActivityInviteToShoutBinding
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.helpers.SESSION_ID_EXTRA
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.gisa.shout.Constants.IS_SHOUT_CONVERSATION
import org.gisa.shout.services.content.handlers.HandshakeBus
import kotlin.getValue

// TODO: Make sure this is based on button-based progress per the OKThanks wireframes.

typealias ShoutHandshakeButtonAction = () -> Unit

interface HandshakeActivity {
    // viewModel, button handlers, headline, subheadline, handshake UI state
    val viewModel: HandshakeViewModel

    fun setupExtras()
    fun setHeadlineText(newText: String)
    fun setBodyText(newText: String)
    fun setHandshakeButtonState(isVisible: Boolean, label: String,handler: ShoutHandshakeButtonAction)
}


class InviteToShoutActivity : SimpleActivity(), HandshakeActivity {

    private val binding: ActivityInviteToShoutBinding by viewBinding(ActivityInviteToShoutBinding::inflate)

    override val viewModel: InviteToShoutViewModel by viewModels()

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
                    setHeadlineText(it.headline ?: "")
                    setBodyText(it.blurb ?: "")
                }
            }
        }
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
    }

    // MARK: Begin text views

    override fun setHeadlineText(newText: String) {
        binding.textViewHeadline.text = newText
    }

    override fun setBodyText(newText: String) {
        binding.textViewBody.text = newText
    }

    override fun setHandshakeButtonState(isVisible: Boolean, label: String, handler: () -> Unit) {
        binding.actionButton.isVisible = isVisible

        if (isVisible) {
            binding.actionButton.text = label
        }
    }


    // END: End text views


    private fun setButtonLabel(newText: String) {
        binding.actionButton.text = newText
    }

    // Mark: Show/hide UI components

    private fun setupButton() {
        binding.actionButton.setOnClickListener {
            launchInvitation()
        }
    }

    // End: Show/hide UI components


    override fun setupExtras() {
        val intent = getIntent()
        val name = intent.getStringExtra(THREAD_TITLE).toString()
        val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER).toString()
        val sessionIdExtra = intent.getLongExtra(SESSION_ID_EXTRA, -1)

        viewModel.setupFromExtras(
            name = name,
            phoneNumber = phoneNumber,
            sessionId = sessionIdExtra,
            context = applicationContext
        )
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

    // New intent

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.handleEvent(intent.action)
    }

    private fun handleClashingHandshakes() {
        TODO("Later versions of Shout will be able to handle it if you are in one handshake but then need to stop and a different handshake begins")
    }

    private fun getPhoneNumber(): String {
        return viewModel.phoneNumber ?: throw Error("Could not get phone number when we needed it")
    }



}
