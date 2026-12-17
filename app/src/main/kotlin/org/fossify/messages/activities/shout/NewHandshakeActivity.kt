package org.fossify.messages.activities.shout

import android.app.role.RoleManager
import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Telephony
import android.provider.Telephony.Threads
import android.view.Menu
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.viewbinding.ViewBinding
import com.google.gson.Gson
import kotlinx.coroutines.launch
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.openNotificationSettings
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.PERMISSION_READ_SMS
import org.fossify.commons.helpers.PERMISSION_SEND_SMS
import org.fossify.commons.models.SimpleContact
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.messages.R
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.databinding.ActivityHandshakeBinding
import org.fossify.messages.extensions.getDefaultSimSubscription
import org.fossify.messages.extensions.getSimCardInformation
import org.fossify.messages.extensions.getSubscriptionBitmap
import org.fossify.messages.extensions.getSubscriptionName
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.isDualSim
import org.fossify.messages.extensions.outgoingSecureMessageUtils
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import tools.shout.mobile.Constants.EXTRA_IS_INVITING_PARTY
import tools.shout.mobile.Constants.EXTRA_SESSION_ID
import tools.shout.mobile.handshake.HandshakeEvent
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import tools.shout.mobile.Constants
import tools.shout.mobile.Constants.EXTRA_IS_SECURE
import tools.shout.mobile.dialogs.BottomSheetSmsDefault
import tools.shout.mobile.handshake.OOBTypeEnum
import tools.shout.mobile.handshake.OOBVerificationCode
import tools.shout.mobile.invite.BottomSheetInvite
import kotlin.getValue


class NewHandshakeActivity : SimpleActivity() {
    private var handshakeSetupStarted = false
    private var isHandshakeActionOnCooldown = false
    private var primaryButtonEnabledByState = false
    private var primaryButtonIsHandshakeAction = false
    private var primaryButtonIsVerificationAction = false
    private var verificationActionDelayStarted = false
    private var verificationActionReady = false
    private val enableVerificationAction = Runnable {
        verificationActionReady = true
        updatePrimaryButtonEnabled()
    }

    private val eventSubscriber = object {
        @Suppress("unused")
        @Subscribe(threadMode = ThreadMode.MAIN)
        fun handleEvent(event: Any) {
            when (event) {
                is HandshakeEvent.InvalidateSession -> {
                    // Handled via Intent extras navigation
                }

                is HandshakeEvent.SmsPermissionsRequired -> {
                    ensureSmsSendingAccess {
                        viewModel.retryHandshakeStep(event.step)
                    }
                }

                is HandshakeEvent.SmsSendFailed -> {
                    Toast.makeText(
                        this@NewHandshakeActivity,
                        getString(
                            R.string.unknown_error_occurred_sending_message,
                            org.fossify.messages.messaging.SmsException.ERROR_SENDING_MESSAGE
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }

                else -> {
                    return
                }
            }
        }
    }

    private val binding: ActivityHandshakeBinding by viewBinding(ActivityHandshakeBinding::inflate)

    val viewModel: NewHandshakeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        showTransparentTop = true
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        temporaryFixForEdges(binding)
        val contactName = getBestContactName()
        title = "\uD83D\uDC99 $contactName"

        updateMaterialActivityViews(
            mainCoordinatorLayout = binding.newShoutRelationshipCoordinator,
            nestedView = binding.mainLayoutHolder,
            useTransparentNavigation = true,
            useTopSearchMenu = false
        )

        binding.mainLayoutHolder.visibility = View.GONE

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    setupUI(state)
                }
            }
        }

        viewModel.ratchetHasInitialized.observe(this, Observer { hasInitialized ->
            if (hasInitialized == true) {
                hideUI()
                launchChatActivity(viewModel.phoneNumber!!, "")
            }
        })

        lifecycleScope.launch {
            viewModel.closeScreenEvent.collect {
                finish()
            }
        }

        lifecycleScope.launch {
            viewModel.shareLinkEvent.collect {
                showShareLink()
            }
        }

        val verificationCodeObserver = Observer<OOBVerificationCode?> { newVerificationCode ->
            newVerificationCode?.also {
                showVerificationCode(it)
                setupUI(viewModel.uiState.value)
            }
        }
        viewModel.verificationCode.observe(this, verificationCodeObserver)

        setupBackButton()
        ensureSmsSendingAccess {
            setupHandshake()
        }
    }

    private fun ensureSmsSendingAccess(onGranted: () -> Unit) {
        if (applicationContext.outgoingSecureMessageUtils.hasSmsSendingAccess()) {
            onGranted()
            return
        }

        BottomSheetSmsDefault().apply {
            completionHandler = {
                if (hasDefaultSmsRole()) {
                    requestSmsPermissions(onGranted)
                } else {
                    finish()
                }
            }
        }.show(supportFragmentManager, "HandshakeDefaultSmsBottomSheet")
    }

    private fun requestSmsPermissions(onGranted: () -> Unit) {
        handlePermission(PERMISSION_READ_SMS) { readSmsGranted ->
            if (!readSmsGranted) {
                finish()
                return@handlePermission
            }

            handlePermission(PERMISSION_SEND_SMS) { sendSmsGranted ->
                if (!sendSmsGranted || !hasDefaultSmsRole()) {
                    finish()
                    return@handlePermission
                }

                handlePermission(PERMISSION_READ_CONTACTS) {
                    handleNotificationPermission { notificationGranted ->
                        if (!notificationGranted) {
                            PermissionRequiredDialog(
                                activity = this,
                                textId = org.fossify.commons.R.string.allow_notifications_incoming_messages,
                                positiveActionCallback = { openNotificationSettings() }
                            )
                        }
                    }

                    onGranted()
                }
            }
        }
    }

    private fun hasDefaultSmsRole(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(this) == packageName
        }

    private fun setupHandshake() {
        if (handshakeSetupStarted || isFinishing) {
            return
        }
        handshakeSetupStarted = true
        setupExtras()
    }

    private fun hideUI() {
        binding.apply {
            mainLayoutHolder.visibility = View.GONE
            updatesHolder.visibility = View.GONE
        }
    }

    override fun onStart() {
        super.onStart()
        EventBus.getDefault().register(eventSubscriber)
    }

    override fun onStop() {
        super.onStop()
        EventBus.getDefault().unregister(eventSubscriber)
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newShoutSessionToolbar, NavigationIcon.Arrow)
        setupToolbarColors()

        val contactName = intent.getStringExtra(Constants.EXTRA_CHAT_PARTNER_NAME)
            ?: intent.getStringExtra(THREAD_TITLE)
            ?: intent.getStringExtra(EXTRA_PHONE_NUMBER)
            ?: "Private Chat"
        binding.newShoutSessionToolbar.title = "\uD83D\uDC99 $contactName"

        binding.newShoutSessionToolbar.setNavigationOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }
    }

    // Overrides theme settings in Fossify superclass
    private fun setupToolbarColors() {
        binding.newShoutSessionToolbar.apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            setTitleTextColor(android.graphics.Color.BLACK)
            setSubtitleTextColor(android.graphics.Color.BLACK)

            val backIcon =
                ContextCompat.getDrawable(context, org.fossify.commons.R.drawable.ic_arrow_left_vector) // or R.drawable.ic_arrow_back / abc_ic_ab_back_material
            backIcon?.let { icon ->
                val wrappedIcon = DrawableCompat.wrap(icon).mutate()
                DrawableCompat.setTint(wrappedIcon, Color.BLACK)
                navigationIcon = wrappedIcon
            }

            overflowIcon?.let { icon ->
                val wrappedIcon = DrawableCompat.wrap(icon).mutate()
                DrawableCompat.setTint(wrappedIcon, android.graphics.Color.BLACK)
                overflowIcon = wrappedIcon
            }

            setNavigationOnClickListener {
                onBackPressedDispatcher.onBackPressed()
            }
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

    private fun setupUI(state: HandshakeUiState) {
        state.apply {
            binding.apply {
                mainLayoutHolder.visibility = View.VISIBLE
                textViewHeadline.text = headline
                textViewBlurb.text = blurb
                progressBar.progress = progress

                primaryButtonLabel?.also {
                    primaryButton.text = it
                }

                secondaryButtonLabel?.also {
                    secondaryButton.text = it
                }

                val isVerificationLoading = verificationCodeIsVisible && viewModel.verificationCode.value == null
                primaryButtonEnabledByState = !isVerificationLoading
                primaryButtonIsHandshakeAction = primaryButtonAction?.let(::isHandshakeAction) == true
                primaryButtonIsVerificationAction =
                    primaryButtonAction === viewModel.buttonConfirmingCodesDoMatch

                if (primaryButtonIsVerificationAction && !isVerificationLoading) {
                    if (!verificationActionDelayStarted) {
                        verificationActionDelayStarted = true
                        verificationActionReady = false
                        primaryButton.postDelayed(
                            enableVerificationAction,
                            VERIFICATION_ACTION_DELAY_MS
                        )
                    }
                } else {
                    primaryButton.removeCallbacks(enableVerificationAction)
                    verificationActionDelayStarted = false
                    verificationActionReady = false
                }

                primaryButtonAction?.also { buttonAction ->
                    primaryButton.setOnClickListener {
                        val isInviteOrAcceptAction = isHandshakeAction(buttonAction)
                        val isVerificationAction =
                            buttonAction === viewModel.buttonConfirmingCodesDoMatch

                        if (
                            !isVerificationLoading &&
                            (!isInviteOrAcceptAction || !isHandshakeActionOnCooldown) &&
                            (!isVerificationAction || verificationActionReady)
                        ) {
                            if (isInviteOrAcceptAction) {
                                isHandshakeActionOnCooldown = true
                                updatePrimaryButtonEnabled()
                                primaryButton.postDelayed({
                                    isHandshakeActionOnCooldown = false
                                    updatePrimaryButtonEnabled()
                                }, HANDSHAKE_ACTION_COOLDOWN_MS)
                            }
                            buttonAction(applicationContext)
                        }
                    }
                }

                secondaryButtonAction?.also { buttonAction ->
                    secondaryButton.setOnClickListener {
                        buttonAction(applicationContext)
                    }
                }

                if (primaryButtonIsVisible) {
                    primaryButton.visibility = View.VISIBLE
                } else {
                    primaryButton.visibility = View.INVISIBLE
                }

                if (hasLesserButtonEmphasis) {
                    primaryButton.backgroundTintList = ContextCompat.getColorStateList(this@NewHandshakeActivity, R.color.ok_thanks_secondary)
                    primaryButton.setTextColor(ContextCompat.getColor(this@NewHandshakeActivity, R.color.ok_thanks_retry_button_text))
                } else {
                    primaryButton.backgroundTintList = ContextCompat.getColorStateList(this@NewHandshakeActivity, R.color.ok_thanks_primary)
                    primaryButton.setTextColor(Color.WHITE)
                }

                if (secondaryButtonIsVisible) {
                    secondaryButton.visibility = View.VISIBLE
                } else {
                    secondaryButton.visibility = View.INVISIBLE
                }

                val showProgress = shouldShowProgress || isVerificationLoading

                progressIndicator.visibility = if (showProgress) View.VISIBLE else View.GONE
                
                if (verificationCodeIsVisible) {
                    if (viewModel.verificationCode.value != null) {
                        showVerificationCode(viewModel.verificationCode.value!!)
                    } else {
                        textViewVerificationCode.visibility = View.GONE
                        emojiVerificationLayout.root.visibility = View.GONE
                    }
                } else {
                    textViewVerificationCode.visibility = View.GONE
                    emojiVerificationLayout.root.visibility = View.GONE
                }

                imageViewMagicEnvelope.visibility = if (!showProgress && !verificationCodeIsVisible) View.VISIBLE else View.GONE
                textViewCountdown.visibility = if (shouldShowElapsedTime) View.VISIBLE else View.GONE

                updatePrimaryButtonEnabled()

                if (hasFailedVerification) {
                    primaryButton.visibility = View.VISIBLE
                    secondaryButton.visibility = View.VISIBLE
                }

                setupSIMChooser()
            }
        }
    }

    private fun updatePrimaryButtonEnabled() {
        binding.primaryButton.isEnabled =
            primaryButtonEnabledByState &&
                (!primaryButtonIsHandshakeAction || !isHandshakeActionOnCooldown) &&
                (!primaryButtonIsVerificationAction || verificationActionReady)
    }

    private fun isHandshakeAction(buttonAction: HandshakeButtonAction): Boolean =
        buttonAction === viewModel.buttonInvitationAction ||
            buttonAction === viewModel.buttonAcceptingAction ||
            buttonAction === viewModel.buttonResendInviteAction

    private companion object {
        const val HANDSHAKE_ACTION_COOLDOWN_MS = 10_000L
        const val VERIFICATION_ACTION_DELAY_MS = 2_000L
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val contactName = getBestContactName()
        title = "💙 $contactName"
        binding.newShoutSessionToolbar.title = "💙 $contactName"
        ensureSmsSendingAccess {
            setupExtras()
        }
    }

    fun setupExtras() {
        intent.apply {
            val name = getBestContactName()
            val phoneNumber = getStringExtra(EXTRA_PHONE_NUMBER)
            val sessionIdExtra = getLongExtra(EXTRA_SESSION_ID, -1)
            val isInvitingParty = getBooleanExtra(EXTRA_IS_INVITING_PARTY, true)

            if (phoneNumber != null && sessionIdExtra != -1L) {
                viewModel.setupFromExtras(
                    name = name,
                    phoneNumber = phoneNumber,
                    sessionId = sessionIdExtra,             // For resuming an ongoing handshake
                    isInvitingParty = isInvitingParty,
                    context = applicationContext,
                )
            }
        }
    }

    private fun setupSIMChooser() {
        if (isDualSim()) {
            val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER).toString()
            var subId = viewModel.getSubscriptionId(applicationContext, phoneNumber)
            if (subId == -1) {
                subId = getDefaultSimSubscription()?.toInt()
                    ?: getSimCardInformation()?.firstOrNull()?.subscriptionId
                    ?: -1
            }

            val simInfos = getSimCardInformation()
            if (!simInfos.isNullOrEmpty()) {
                if (subId == -1 || simInfos.none { it.subscriptionId == subId }) {
                    subId = simInfos.first().subscriptionId
                }
                binding.simChooserLayout.visibility = View.VISIBLE
                binding.simChooserName.visibility = View.VISIBLE
                binding.simChooserName.text = getSubscriptionName(subId.toLong())
                binding.simChooserIcon.setImageBitmap(getSubscriptionBitmap(subId))

                binding.simChooserIcon.setOnClickListener {
                    val popupMenu = PopupMenu(this, binding.simChooserIcon)
                    popupMenu.menuInflater.inflate(R.menu.menu_sim_chooser, popupMenu.menu)
                    simInfos.forEach { subscription ->
                        popupMenu.menu.add(Menu.NONE, subscription.subscriptionId, Menu.NONE, subscription.carrierName)
                    }
                    popupMenu.setOnMenuItemClickListener { item ->
                        viewModel.setSubscriptionId(applicationContext, intent.getStringExtra(EXTRA_PHONE_NUMBER).toString(), item.itemId)
                        binding.simChooserIcon.setImageBitmap(getSubscriptionBitmap(item.itemId))
                        binding.simChooserName.text = getSubscriptionName(item.itemId.toLong())
                        Toast.makeText(applicationContext, "SIM card changed: ${item.title} - ${item.itemId}", Toast.LENGTH_SHORT).show()
                        true
                    }
                    popupMenu.show()
                }
            } else {
                binding.simChooserLayout.visibility = View.GONE
            }
        } else {
            binding.simChooserLayout.visibility = View.GONE
        }
    }


    fun launchChatActivity(phoneNumber: String, name: String, body: String = "") {
        hideKeyboard()
        val numbers = phoneNumber.split(";").toSet()
        val number = if (numbers.size == 1) phoneNumber else Gson().toJson(numbers)

        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, getThreadId(numbers))
            putExtra(THREAD_TITLE, name)
            putExtra(THREAD_TEXT, body.ifEmpty { intent.getStringExtra(Intent.EXTRA_TEXT) })
            putExtra(THREAD_NUMBER, number)
            putExtra(EXTRA_PHONE_NUMBER, viewModel.phoneNumber)
            putExtra(EXTRA_SESSION_ID, viewModel.sessionId)
            putExtra(EXTRA_IS_SECURE, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)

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
            finish()
        }
    }

    private fun setupBackButton() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (viewModel.uiState.value.hasCommitedToHandshake) {
                    finish()
                }
                else {
                    viewModel.deleteSession {
                        finish()
                    }
                }
            }
        })
    }



    private fun showVerificationCode(code: OOBVerificationCode) {
        when(code.type) {
            OOBTypeEnum.EMOJI -> showEmojiVerificationCode(code)
            OOBTypeEnum.DECIMAL -> showDecimalVerificationCode(code)
        }
    }

    private fun showEmojiVerificationCode(code: OOBVerificationCode) {
        binding.textViewVerificationCode.visibility = View.GONE
        binding.emojiVerificationLayout.root.visibility = View.VISIBLE

        code.emojiList?.also { emojis ->
            if (emojis.size >= 3) {
                binding.emojiVerificationLayout.emoji1.text = emojis[0]
                binding.emojiVerificationLayout.emoji2.text = emojis[1]
                binding.emojiVerificationLayout.emoji3.text = emojis[2]
                binding.emojiVerificationLayout.emoji4.text = emojis[3]
            } else { throw Exception("Invalid emoji length") }
        }

        code.meta?.also { labels ->
            if (labels.size >= 3) {
                binding.emojiVerificationLayout.label1.text = labels[0]
                binding.emojiVerificationLayout.label2.text = labels[1]
                binding.emojiVerificationLayout.label3.text = labels[2]
                binding.emojiVerificationLayout.label4.text = labels[3]
            }
        }
    }

    private fun showDecimalVerificationCode(code: OOBVerificationCode) {
        binding.emojiVerificationLayout.root.visibility = View.GONE
        binding.textViewVerificationCode.visibility = View.VISIBLE
        binding.textViewVerificationCode.text = code.secretCode
    }

    private fun showInviteDialog(contact: SimpleContact) {
        val bottomSheet = BottomSheetInvite()
        bottomSheet.contactName = contact.name
        bottomSheet.inviteHandler = { message ->
            val phoneNumber = contact.phoneNumbers.firstOrNull()?.normalizedNumber
            if (phoneNumber != null) {
                launchThreadWithInvite(phoneNumber, contact.name, message)
            }
        }
        bottomSheet.show(supportFragmentManager, "InviteBottomSheet")
    }

    private fun launchThreadWithInvite(phoneNumber: String, name: String, message: String) {
        val threadId = Threads.getOrCreateThreadId(this, phoneNumber)
        Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, threadId)
            putExtra(THREAD_TITLE, name)
            putExtra(THREAD_NUMBER, phoneNumber)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(THREAD_TEXT, message)
            startActivity(this)
        }
        finish()
    }

    private fun showShareLink() {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Join me on Shout Messages! ${Constants.WEBSITE_URL}")
        }
        startActivity(Intent.createChooser(shareIntent, "Share Shout Messages via"))
    }

    private fun temporaryFixForEdges(binding: ViewBinding) {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            insets
        }
    }

    private fun getBestContactName(): String {
        return intent.getStringExtra(Constants.EXTRA_CHAT_PARTNER_NAME)
            ?: intent.getStringExtra(THREAD_TITLE)
            ?: intent.getStringExtra(EXTRA_PHONE_NUMBER)
            ?: "Private Chat"

    }


}
