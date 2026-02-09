package org.fossify.messages.activities.shout

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.net.Uri
import android.os.Bundle
import android.view.View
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
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.helpers.SESSION_ID_EXTRA
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.gisa.shout.Constants.EXTRA_IS_SHOUT
import kotlin.getValue


// TODO: Buttons for Invite, Confirm. XML, click handlers, visibility

interface HandshakeActivity {
    val viewModel: HandshakeViewModel

    fun setupExtras()


    fun onFinishedHandshake()

}


class NewHandshakeActivity : SimpleActivity(), HandshakeActivity {

    private val binding: ActivityHandshakeBinding by viewBinding(ActivityHandshakeBinding::inflate)

    override val viewModel: HandshakeViewModel by viewModels()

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
                    binding.textViewHeadline.text = it.headline
                    binding.textViewBody.text = it.blurb
                    binding.progressBar.progress = it.progress

                    it.buttonAction?.also { buttonAction ->
                        binding.proceedButton.setOnClickListener {
                            buttonAction(applicationContext)
                        }
                    }

                    if (it.buttonIsVisible) {
                        binding.proceedButton.visibility = View.VISIBLE
                    }
                    else {
                        binding.proceedButton.visibility = View.INVISIBLE
                    }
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
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newShoutRelationshipToolbar, NavigationIcon.Arrow)
    }

    private fun setupUI() {
        binding.proceedButton.text = "Send invitation"
    }

    // Mark: Show/hide UI components

    override fun onFinishedHandshake() {
        TODO("Go to next activity, not yet implemented")
    }

    override fun setupExtras() {
        val intent = getIntent()
        val name = intent.getStringExtra(THREAD_TITLE).toString()
        val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER).toString()
        val sessionIdExtra = intent.getLongExtra(SESSION_ID_EXTRA, -1)
        val isInvitingParty = intent.getBooleanExtra(EXTRA_IS_INVITING_PARTY, true)

        viewModel.setupFromExtras(
            name = name,
            phoneNumber = phoneNumber,
            sessionId = sessionIdExtra, // For resuming an ongoing handshake
            isInvitingParty = isInvitingParty,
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

            startActivity(this)
        }
    }

    // New intent

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.handleIncomingEvent(intent.action, getPhoneNumber())
    }

    private fun getPhoneNumber(): String {
        return viewModel.phoneNumber ?: throw Error("Could not get phone number when we needed it")
    }



}
