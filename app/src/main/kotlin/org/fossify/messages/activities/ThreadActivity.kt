package org.fossify.messages.activities

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.graphics.drawable.DrawableCompat
import android.graphics.drawable.LayerDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Telephony
import android.provider.Telephony.Sms.MESSAGE_TYPE_QUEUED
import android.provider.Telephony.Sms.STATUS_NONE
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionInfo
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.RelativeLayout
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.edit
import androidx.core.content.res.ResourcesCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.dialogs.FeatureLockedDialog
import org.fossify.commons.dialogs.PermissionRequiredDialog
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.addBlockedNumber
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getBottomNavigationBackgroundColor
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getFilenameFromUri
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.getMyFileUri
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.getTextSize
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.isDynamicTheme
import org.fossify.commons.extensions.isOrWasThankYouInstalled
import org.fossify.commons.extensions.isVisible
import org.fossify.commons.extensions.launchActivityIntent
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.notificationManager
import org.fossify.commons.extensions.onTextChangeListener
import org.fossify.commons.extensions.openRequestExactAlarmSettings
import org.fossify.commons.extensions.realScreenSize
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.showKeyboard
import org.fossify.commons.extensions.toInt
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.value
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.ContactsHelper
import org.fossify.commons.helpers.ExportResult
import org.fossify.commons.helpers.KEY_PHONE
import org.fossify.commons.helpers.MyContactsContentProvider
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.PERMISSION_READ_SMS
import org.fossify.commons.helpers.PERMISSION_READ_PHONE_STATE
import org.fossify.commons.helpers.PERMISSION_SEND_SMS
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.VcfExporter
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.helpers.isSPlus
import org.fossify.commons.models.PhoneNumber
import org.fossify.commons.models.RadioItem
import org.fossify.commons.models.SimpleContact
import org.fossify.commons.views.MyRecyclerView
import org.fossify.messages.BuildConfig
import org.fossify.messages.R
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.activities.shout.PrepareImageActivity
import org.fossify.messages.activities.shout.SecureImageActivity
import org.fossify.messages.activities.shout.ThreadActivityViewModel
import org.fossify.messages.adapters.AttachmentsAdapter
import org.fossify.messages.adapters.AutoCompleteTextViewAdapter
import org.fossify.messages.adapters.ThreadAdapter
import org.fossify.messages.databinding.ActivityThreadBinding
import org.fossify.messages.databinding.ItemSelectedContactBinding
import org.fossify.messages.dialogs.InvalidNumberDialog
import org.fossify.messages.dialogs.RenameConversationDialog
import org.fossify.messages.dialogs.ScheduleMessageDialog
import org.fossify.messages.dialogs.StandardChatNudgeDialog
import tools.shout.mobile.dialogs.BottomSheetSmsDefault
import org.fossify.messages.extensions.clearExpiredScheduledMessages
import org.fossify.messages.extensions.config
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.shoutsDb
import org.fossify.messages.extensions.createTemporaryThread
import org.fossify.messages.extensions.deleteConversationByThreadId
import org.fossify.messages.extensions.deleteMessage
import org.fossify.messages.extensions.deleteScheduledMessage
import org.fossify.messages.extensions.deleteSecureConversation
import org.fossify.messages.extensions.deleteSmsDraft
import org.fossify.messages.extensions.dialNumber
import org.fossify.messages.extensions.emptyMessagesRecycleBinForConversation
import org.fossify.messages.extensions.getAddresses
import org.fossify.messages.extensions.getDefaultKeyboardHeight
import org.fossify.messages.extensions.getFileSizeFromUri
import org.fossify.messages.extensions.getMessages
import org.fossify.messages.extensions.getSmsDraft
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.getThreadWasViewedPreviously
import org.fossify.messages.extensions.markThreadIsViewed
import org.fossify.messages.extensions.getThreadParticipants
import org.fossify.messages.extensions.getThreadTitle
import org.fossify.messages.extensions.indexOfFirstOrNull
import org.fossify.messages.extensions.isGifMimeType
import org.fossify.messages.extensions.isImageMimeType
import org.fossify.messages.extensions.launchConversationDetails
import org.fossify.messages.extensions.loggingUtils
import org.fossify.messages.extensions.markMessageRead
import org.fossify.messages.extensions.markThreadMessagesUnread
import org.fossify.messages.extensions.messagesDb
import org.fossify.messages.extensions.moveMessageToRecycleBin
import org.fossify.messages.extensions.removeDiacriticsIfNeeded
import org.fossify.messages.extensions.renameConversation
import org.fossify.messages.receivers.DEFAULT_SMS_PREFS_SETTINGS
import org.fossify.messages.receivers.PREF_USER_RETURNED_TO_SHOUT_AFTER_ABANDONING
import org.fossify.messages.extensions.restoreAllMessagesFromRecycleBinForConversation
import org.fossify.messages.extensions.restoreMessageFromRecycleBin
import tools.shout.mobile.models.seemsLikeHandshake
import tools.shout.mobile.models.seemsLikeResendRequest
import tools.shout.mobile.models.seemsLikeSecureMessage
import org.fossify.messages.extensions.saveSmsDraft
import org.fossify.messages.extensions.outgoingSecureMessageUtils
import org.fossify.messages.extensions.phoneNumberUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.sessionUtils
import org.fossify.messages.extensions.showWithAnimation
import org.fossify.messages.extensions.subscriptionManagerCompat
import org.fossify.messages.extensions.toArrayList
import org.fossify.messages.extensions.updateConversationArchivedStatus
import org.fossify.messages.extensions.updateLastConversationMessage
import org.fossify.messages.extensions.updateScheduledMessagesThreadId
import org.fossify.messages.helpers.CAPTURE_AUDIO_INTENT
import org.fossify.messages.helpers.CAPTURE_PHOTO_INTENT
import org.fossify.messages.helpers.CAPTURE_VIDEO_INTENT
import org.fossify.messages.helpers.FILE_SIZE_NONE
import org.fossify.messages.helpers.EXTRA_FROM_NEW_CONVERSATION_ACTIVITY
import org.fossify.messages.helpers.IS_LAUNCHED_FROM_SHORTCUT
import org.fossify.messages.helpers.IS_RECYCLE_BIN
import org.fossify.messages.helpers.MESSAGES_LIMIT
import org.fossify.messages.helpers.PICK_CONTACT_INTENT
import org.fossify.messages.helpers.PICK_DOCUMENT_INTENT
import org.fossify.messages.helpers.PICK_PHOTO_DEFAULT_INTENT
import org.fossify.messages.helpers.PICK_PHOTO_SHOUT_INTENT
import org.fossify.messages.helpers.PICK_SAVE_FILE_INTENT
import org.fossify.messages.helpers.PICK_VIDEO_INTENT
import org.fossify.messages.helpers.SEARCHED_MESSAGE_ID
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.helpers.generateRandomId
import org.fossify.messages.messaging.cancelScheduleSendPendingIntent
import org.fossify.messages.messaging.isLongMmsMessage
import org.fossify.messages.messaging.isShortCodeWithLetters
import org.fossify.messages.messaging.scheduleMessage
import org.fossify.messages.models.Attachment
import org.fossify.messages.models.AttachmentSelection
import org.fossify.messages.models.Conversation
import org.fossify.messages.models.Events
import org.fossify.messages.models.Message
import org.fossify.messages.models.MessageAttachment
import org.fossify.messages.models.SIMCard
import org.fossify.messages.models.ThreadItem
import org.fossify.messages.models.ThreadItem.ThreadDateTime
import org.fossify.messages.models.ThreadItem.ThreadError
import org.fossify.messages.models.ThreadItem.ThreadLoading
import org.fossify.messages.models.ThreadItem.ThreadSending
import org.fossify.messages.models.ThreadItem.ThreadSent
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import org.joda.time.DateTime
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.getValue
import tools.shout.mobile.Constants
import tools.shout.mobile.Constants.EXTRA_IS_SECURE
import tools.shout.mobile.Constants.EXTRA_ORIGINAL_IMAGE_URI
import tools.shout.mobile.Constants.EXTRA_CHAT_PARTNER_NAME
import tools.shout.mobile.Constants.EXTRA_SESSION_ID
import tools.shout.mobile.Constants.EXTRA_SHOUT_ATTACHMENT_ID
import tools.shout.mobile.handshake.HandshakeEvent
import tools.shout.mobile.models.Session
import tools.shout.mobile.models.SessionId
import tools.shout.mobile.utils.phone.E164PhoneNumber


class ThreadActivity : SimpleActivity() {
    private val MIN_DATE_TIME_DIFF_SECS = 300
    private val TYPE_EDIT = 14
    private val TYPE_SEND = 15
    private val TYPE_DELETE = 16

    private val SCROLL_TO_BOTTOM_FAB_LIMIT = 20

    private var threadId = 0L

    private var currentSIMCardIndex = 0
    private var isActivityVisible = false
    private var refreshedSinceSent = false
    private var threadItems: ArrayList<ThreadItem>
        get() {
            return viewModel.threadItems.value.toArrayList()
        }
        set(newValue) {
            viewModel.updateThreadItems(newValue.toList())
        }
    private var bus: EventBus? = null
    private val eventSubscriber = object {
        @Suppress("unused")
        @Subscribe(threadMode = ThreadMode.ASYNC)
        fun handleEvent(event: Any) {
            when(event) {
                is Events.RefreshMessages -> refreshMessages()
                is HandshakeEvent.InvalidateSession -> {
                    val sessionId = event.sessionId
                    if (sessionId == viewModel.getSessionId()) {
                        handleInvalidationOfSession()
                    }
                }
            }
        }
    }
    private var conversation: Conversation? = null
    private var participants = ArrayList<SimpleContact>()
    private var privateContacts = ArrayList<SimpleContact>()
    private var messages: ArrayList<Message>
        get() {
            return viewModel.messages.value.toArrayList()
        }
        set(newValue) {
            viewModel.updateMessages(newValue.toList())
        }

    private val availableSIMCards = ArrayList<SIMCard>()
    private var lastAttachmentUri: String? = null
    private var capturedImageUri: Uri? = null
    private var loadingOlderMessages = false
    private var allMessagesFetched = false
    private var oldestMessageDate = -1
    private var isRecycleBin = false
    private var isLaunchedFromShortcut = false

    private var isScheduledMessage: Boolean = false
    private var messageToResend: Long? = null
    private var scheduledMessage: Message? = null
    private lateinit var scheduledDateTime: DateTime

    private var isAttachmentPickerVisible = false

    private var estimateNumMessagesForShoutText: Int = 0

    private var estimatedNumMessagesForShoutAttachment: Int = 0
    private var threadWasViewedPreviously = false
    private var standardChatNudgeDialog: StandardChatNudgeDialog? = null

    private val isSecureChat: Boolean
        get() = getIsSecureFromExtras()

    private val threadTitle: String
        get() = getThreadTitleFromExtra()

    private val mainPartnerName: String
        get() = conversation?.contactName?.takeIf { it.isNotEmpty() } ?: getPrimaryChatPartnerName() ?: threadTitle

    private val estimateTotalNumMessagesForShout: Int
        get() = (estimatedNumMessagesForShoutAttachment + estimateNumMessagesForShoutText)

    private val isPotentiallyALargeSMSBurst: Boolean
        get() = estimateTotalNumMessagesForShout > Constants.WARN_IF_THIS_MANY_MESSAGES

    private var shoutPrepareActivityResultLaunch: ActivityResultLauncher<Intent>? = null

    private val viewModel: ThreadActivityViewModel by viewModels()

    private val binding by viewBinding(ActivityThreadBinding::inflate)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        finish()
        startActivity(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        super.onCreate(savedInstanceState)

        setContentView(binding.root)
        temporaryFixForEdges(binding)
        setupOptionsMenu()
        enableOrDisableShoutUIFeatures()
        refreshMenuItems()

        updateMaterialActivityViews(
            mainCoordinatorLayout = binding.threadCoordinator,
            nestedView = null,
            useTransparentNavigation = false,
            useTopSearchMenu = false
        )
        setupMaterialScrollListener(null, binding.threadToolbar)

        val extras = intent.extras
        if (extras == null) {
            toast(org.fossify.commons.R.string.unknown_error_occurred)
            finish()
            return
        }

        viewModel.setup(
            rawAddress=getBasicPhoneNumberFromIntent(),
            nameOfChatPartner=threadTitle,
            isSecureChat = isSecureChat,
            context = applicationContext)

        if (isSecureChat) {
            observeShoutData()
        }

        threadId = intent.getLongExtra(THREAD_ID, 0L)

        getThreadTitleFromExtra().let {
            binding.threadToolbar.title = getSecureAwareTitleFromBaseTitle(it, isSecureChat)
        }

        isRecycleBin = intent.getBooleanExtra(IS_RECYCLE_BIN, false)
        isLaunchedFromShortcut = intent.getBooleanExtra(IS_LAUNCHED_FROM_SHORTCUT, false)

        bus = EventBus.getDefault()
        bus?.register(eventSubscriber)

        loadConversation()
        setupAttachmentPickerView()
        setupKeyboardListener()
        hideAttachmentPicker()
        maybeSetupRecycleBinView()
    }

    override fun onResume() {
        super.onResume()
        loggingUtils.secureLog("Entered a chat. Secure: $isSecureChat")
        setupToolbar(
            toolbar = binding.threadToolbar,
            toolbarNavigationIcon = NavigationIcon.Arrow,
            statusBarColor = if (isSecureChat) resources.getColor(R.color.ok_thanks_secondary, applicationContext.theme) else getProperBackgroundColor()
        )
        enableOrDisableShoutUIFeatures()

        isActivityVisible = true

        if (!isSecureChat && !isRecycleBin) {
            val openedFromNewConversation = intent.getBooleanExtra(
                EXTRA_FROM_NEW_CONVERSATION_ACTIVITY,
                false
            )
            intent.removeExtra(EXTRA_FROM_NEW_CONVERSATION_ACTIVITY)
            threadWasViewedPreviously = getThreadWasViewedPreviously(threadId)
            val defaultSmsPreferences =
                getSharedPreferences(DEFAULT_SMS_PREFS_SETTINGS, Context.MODE_PRIVATE)
            defaultSmsPreferences.edit {
                putBoolean(PREF_USER_RETURNED_TO_SHOUT_AFTER_ABANDONING, false)
            }

            if (threadWasViewedPreviously && !openedFromNewConversation) {
                standardChatNudgeDialog = standardChatNudgeDialog
                    ?: StandardChatNudgeDialog(this, binding.threadCoordinator, binding.threadToolbar) {
                        launchSecureChat()
                    }
                standardChatNudgeDialog?.show()
            }
            if (threadId != 0L) {
                markThreadIsViewed(threadId)
            }
        }

        notificationManager.cancel(threadId.hashCode())

        ensureBackgroundThread {
            val newConv = conversationsDB.getConversationWithThreadId(threadId)
            if (newConv != null) {
                conversation = newConv
                runOnUiThread {
                    setupThreadTitle()
                    binding.threadMessagesList.adapter?.notifyDataSetChanged()
                }
            }

            val smsDraft = getSmsDraft(threadId, isSecureChat)
            if (smsDraft.isNotEmpty()) {
                runOnUiThread {
                    binding.messageHolder.threadTypeMessage.setText(smsDraft)
                    binding.messageHolder.threadTypeMessage.setSelection(smsDraft.length)
                }
            }
        }

        val bottomBarColor = getBottomBarColor()
        binding.messageHolder.root.setBackgroundColor(bottomBarColor)
        binding.shortCodeHolder.root.setBackgroundColor(bottomBarColor)
        updateNavigationBarColor(bottomBarColor)
    }

    override fun onPause() {
        super.onPause()
        saveDraftMessage()
        bus?.post(Events.RefreshMessages())
        isActivityVisible = false
    }

    override fun onStop() {
        super.onStop()
        saveDraftMessage()
    }

    override fun onBackPressed() {
        isAttachmentPickerVisible = false
        if (binding.messageHolder.attachmentPickerHolder.isVisible()) {
            hideAttachmentPicker()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bus?.unregister(eventSubscriber)
    }

    private fun saveDraftMessage() {
        val draftMessage = binding.messageHolder.threadTypeMessage.value
        ensureBackgroundThread {
            if (draftMessage.isNotEmpty() && getAttachmentSelections().isEmpty()) {
                saveSmsDraft(draftMessage, threadId, isSecureChat)
            } else {
                deleteSmsDraft(threadId, isSecureChat)
            }
        }
    }

    private fun refreshMenuItems() {
        val firstPhoneNumber = participants.firstOrNull()?.phoneNumbers?.firstOrNull()?.value
        val archiveFeatureIsEnabled = config.isArchiveAvailable

        binding.threadToolbar.menu.apply {
            findItem(R.id.begin_secure_chat).isVisible = !isSecureChat
            findItem(R.id.delete).isVisible = threadItems.isNotEmpty()
            findItem(R.id.rename_conversation).isVisible =
                participants.size > 1 && conversation != null && !isRecycleBin
            findItem(R.id.conversation_details).isVisible = conversation != null && !isRecycleBin
            findItem(R.id.manage_people).isVisible = !isSpecialNumber() && !isRecycleBin && !isSecureChat
            findItem(R.id.mark_as_unread).isVisible = threadItems.isNotEmpty() && !isRecycleBin

            val isArchived = if (isSecureChat) conversation?.isSecureArchived == true else conversation?.isArchived == true
            if (archiveFeatureIsEnabled) {
                findItem(R.id.archive).isVisible = archiveFeatureIsEnabled && !isArchived
                findItem(R.id.unarchive).isVisible = archiveFeatureIsEnabled && isArchived
            }
            else {
                findItem(R.id.archive).isVisible = false
                findItem(R.id.unarchive).isVisible = false
            }

            // allow saving number in cases when we don't have it stored yet, and it is a casual readable number
            findItem(R.id.add_number_to_contact).isVisible =
                participants.size == 1 && participants.first().name == firstPhoneNumber && firstPhoneNumber.any {
                    it.isDigit()
                } && !isRecycleBin
        }
    }

    private fun setupOptionsMenu() {
        binding.threadToolbar.setOnMenuItemClickListener { menuItem ->
            if (
                participants.isEmpty() &&
                menuItem.itemId != R.id.archive &&
                menuItem.itemId != R.id.unarchive
            ) {
                return@setOnMenuItemClickListener true
            }

            when (menuItem.itemId) {
                R.id.begin_secure_chat -> launchSecureChat()
                R.id.delete -> askConfirmDelete()
                R.id.rename_conversation -> renameConversation()
                R.id.conversation_details -> launchConversationDetails(threadId, isSecureChat)
                R.id.add_number_to_contact -> addNumberToContact()
                R.id.manage_people -> managePeople()
                R.id.mark_as_unread -> markAsUnread()
                R.id.archive -> archiveConversation()
                R.id.unarchive -> unarchiveConversation()
                else -> return@setOnMenuItemClickListener false
            }
            return@setOnMenuItemClickListener true
        }
    }

    fun enableOrDisableShoutUIFeatures() {
        if (isSecureChat) {
            enableShout()
        }
        else {
            disableShout()
        }
    }

   private fun observeShoutData() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.shouts.collect {
                        refreshMessages()
                    }
                }
                launch {
                    viewModel.incomingProgressBarStates.collect {
                        setupAdapterAndUpdateMessages(scrollToBottom = false)
                    }
                }
                launch {
                    viewModel.outgoingProgressBarState.collect {
                        setupAdapterAndUpdateMessages(scrollToBottom = false)
                    }
                }
            }
        }
    }

    private fun getThreadTitleFromExtra(): String {
        val title = intent.getStringExtra(THREAD_TITLE) ?: getSafePhoneNumberFromIntent()
        return title ?: "Unknown chat"
    }

    private fun getPrimaryChatPartnerName(): String? {
        return viewModel.name ?: intent.getStringExtra(EXTRA_CHAT_PARTNER_NAME)
    }

    private fun getSecureAwareTitleFromBaseTitle(baseTitle: String, isSecure: Boolean): String? {
        return if (isSecure) {
            "\uD83D\uDC99 $baseTitle"
        } else {
            "$baseTitle"
        }

    }

    private fun getIsSecureFromExtras(): Boolean {
        return intent.getBooleanExtra(EXTRA_IS_SECURE, false)
    }

    private fun shouldUserSendAsShout(): Boolean {
        return isSecureChat
    }
    
    fun enableShout() {
        setupAppearanceForSecureMode(true)
    }

    fun disableShout() {
        setupAppearanceForSecureMode(false)
        setupAdapterAndUpdateMessages(scrollToBottom = false)
    }

    fun showOrHideAdvancedMessageOptions(isChecked: Boolean) {
        binding.messageHolder.attachmentPicker.chooseVideo.beVisibleIf(!isChecked)
        binding.messageHolder.attachmentPicker.scheduleMessage.beVisibleIf(!isChecked)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, resultData: Intent?) {
        super.onActivityResult(requestCode, resultCode, resultData)
        if (resultCode != RESULT_OK) return
        val data = resultData?.data
        messageToResend = null

        if (requestCode == CAPTURE_PHOTO_INTENT && capturedImageUri != null) {
            addAttachment(capturedImageUri!!)
        } else if (data != null) {
            when (requestCode) {
                CAPTURE_VIDEO_INTENT,
                PICK_DOCUMENT_INTENT,
                CAPTURE_AUDIO_INTENT,
                PICK_PHOTO_DEFAULT_INTENT,
                PICK_VIDEO_INTENT -> addAttachment(data)
                PICK_CONTACT_INTENT -> addContactAttachment(data)
                PICK_SAVE_FILE_INTENT -> saveAttachment(resultData)
                PICK_PHOTO_SHOUT_INTENT -> prepareImageForShoutSegments(data, mainPartnerName.takeIf { it.isNotBlank() } ?: threadTitle)
            }
        }
    }

    private fun setupCachedMessages(callback: () -> Unit) {
        ensureBackgroundThread {
            lifecycleScope

            messages = try {
                if (isRecycleBin) {
                    messagesDb.getThreadMessagesFromRecycleBin(threadId)
                } else {
                    if (config.useRecycleBin) {
                        // Note this is an alternative mode we don't support yet in Shout
                        messagesDb.getNonRecycledThreadMessages(threadId)
                    } else {
                        messagesDb.getThreadMessages(threadId)
                    }
                }.filterNot { message ->
                    message.seemsLikeResendRequest(this) ||
                        message.seemsLikeHandshake(this) ||
                        message.seemsLikeSecureMessage()
                }.toMutableList() as ArrayList<Message>
            } catch (e: Exception) {
                ArrayList()
            }
            val currentMessages = messages
            clearExpiredScheduledMessages(threadId, currentMessages)
            currentMessages.removeAll { it.isScheduled && it.millis() < System.currentTimeMillis() }
            currentMessages.sortBy { it.date }
            messages = if (currentMessages.size > MESSAGES_LIMIT) {
                ArrayList(currentMessages.takeLast(MESSAGES_LIMIT))
            } else {
                currentMessages
            }

            setupParticipants()
            setupAdapterAndUpdateMessages(scrollToBottom = true)

            runOnUiThread {
                if (messages.isEmpty()) {
                    window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
                    binding.messageHolder.threadTypeMessage.requestFocus()
                }

                setupThreadTitle()
                setupSIMSelector()
                updateMessageType()
                callback()
            }
        }
    }

    private fun setupThread() {
        if (conversation == null && isLaunchedFromShortcut) {
            if (isTaskRoot) {
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    startActivity(this)
                }
            }
            finish()
            return
        }
        val privateCursor = getMyContactsCursor(favoritesOnly = false, withPhoneNumbersOnly = true)
        ensureBackgroundThread {
            privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)

            val cachedMessagesCode = messages.clone().hashCode()
            if (!isRecycleBin) {
                messages = getMessages(threadId, true)
                if (config.useRecycleBin) {
                    val recycledMessages =
                        messagesDb.getThreadMessagesFromRecycleBin(threadId).map { it.id }
                    messages = messages.filter { !recycledMessages.contains(it.id) }
                        .toMutableList() as ArrayList<Message>
                }
            }

            val hasParticipantWithoutName = participants.any { contact ->
                contact.phoneNumbers.map { it.normalizedNumber }.contains(contact.name)
            }

            try {
                if (participants.isNotEmpty() && messages.hashCode() == cachedMessagesCode && !hasParticipantWithoutName) {
                    setupAdapterAndUpdateMessages()
                    return@ensureBackgroundThread
                }
            } catch (ignored: Exception) {
            }

            setupParticipants()

            // check if no participant came from a privately stored contact in Simple Contacts
            if (privateContacts.isNotEmpty()) {
                val senderNumbersToReplace = HashMap<String, String>()
                participants.filter { it.doesHavePhoneNumber(it.name) }.forEach { participant ->
                    privateContacts.firstOrNull { it.doesHavePhoneNumber(participant.phoneNumbers.first().normalizedNumber) }
                        ?.apply {
                            senderNumbersToReplace[participant.phoneNumbers.first().normalizedNumber] =
                                name
                            participant.name = name
                            participant.photoUri = photoUri
                        }
                }

                messages.forEach { message ->
                    if (senderNumbersToReplace.keys.contains(message.senderName)) {
                        message.senderName = senderNumbersToReplace[message.senderName]!!
                    }
                }
            }

            if (participants.isEmpty()) {
                val name = intent.getStringExtra(THREAD_TITLE) ?: ""
                val number = intent.getStringExtra(THREAD_NUMBER)
                if (number == null) {
                    toast(org.fossify.commons.R.string.unknown_error_occurred)
                    finish()
                    return@ensureBackgroundThread
                }

                val phoneNumber = PhoneNumber(number, 0, "", number)
                val contact = SimpleContact(
                    rawId = 0,
                    contactId = 0,
                    name = name,
                    photoUri = "",
                    phoneNumbers = arrayListOf(phoneNumber),
                    birthdays = ArrayList(),
                    anniversaries = ArrayList()
                )
                participants.add(contact)
            }

            if (!isRecycleBin) {
                messages.chunked(30).forEach { currentMessages ->
                    messagesDb.insertMessages(*currentMessages.toTypedArray())
                }
            }

            setupAttachmentSizes()
            setupAdapterAndUpdateMessages(scrollToBottom = true)
            runOnUiThread {
                setupThreadTitle()
                setupSIMSelector()
            }
        }
    }

    private fun getOrCreateThreadAdapter(): ThreadAdapter {
        var currAdapter = binding.threadMessagesList.adapter
        if (currAdapter == null) {
            currAdapter = ThreadAdapter(
                activity = this,
                recyclerView = binding.threadMessagesList,
                itemClick = { handleItemClick(it) },
                isRecycleBin = isRecycleBin,
                isSecure = getIsSecureFromExtras(),
                shouldShowSecureMessages = isSecureChat,
                launchSecureImageActivity = { id ->
                    openSecureAttachment(id)
                },
                deleteMessages = { messages, toRecycleBin, fromRecycleBin ->
                    deleteMessages(
                        messages,
                        toRecycleBin,
                        fromRecycleBin
                    )
                },
                fetchEncryptedAttachment = { id ->
                    viewModel.fetchShoutAttachment(id)
                },
                cancelSendingJob = { id ->
                    viewModel.cancelSendingJob(id)
                },
                cancelIncomingImage = { messageId ->
                    viewModel.cancelIncomingImage(messageId)
                },
                mainChatPartnerName = mainPartnerName,
                mainChatPartnerPhotoUri = participants.firstOrNull()?.photoUri,
                isShowingThumbnails = { conversation?.isShowingThumbnails ?: true }
            )

            binding.threadMessagesList.adapter = currAdapter
            binding.threadMessagesList.endlessScrollListener =
                object : MyRecyclerView.EndlessScrollListener {
                    override fun updateBottom() {}

                    override fun updateTop() {
                        fetchNextMessages()
                    }
                }
        }
        return currAdapter as ThreadAdapter
    }

    private fun setupAdapterAndUpdateMessages(scrollToBottom: Boolean = false) {
        threadItems = gatherThreadItems()

        runOnUiThread {
            refreshMenuItems()
            val adapter = getOrCreateThreadAdapter()

            val lastPosition = adapter.itemCount - 1
            val layoutManager = binding.threadMessagesList.layoutManager as? LinearLayoutManager
            val lastVisiblePosition = layoutManager?.findLastVisibleItemPosition() ?: 0
            val isCloseToBottom = lastPosition == -1 || (lastPosition - lastVisiblePosition <= SCROLL_TO_BOTTOM_FAB_LIMIT)

            // Pass the updated items
            adapter.updateMessages(threadItems, scrollPosition = -1)

            if (scrollToBottom || isCloseToBottom) {
                // Force scroll on layout pass
                binding.threadMessagesList.post {
                    val newLastIndex = adapter.itemCount - 1
                    if (newLastIndex >= 0) {
                        binding.threadMessagesList.scrollToPosition(newLastIndex)
                    }
                }
            }
        }

        SimpleContactsHelper(this).getAvailableContacts(false) { contacts ->
            contacts.addAll(privateContacts)
            runOnUiThread {
                val adapter = AutoCompleteTextViewAdapter(this, contacts)
                binding.addContactOrNumber.setAdapter(adapter)
                binding.addContactOrNumber.imeOptions = EditorInfo.IME_ACTION_NEXT
                binding.addContactOrNumber.setOnItemClickListener { _, _, position, _ ->
                    val currContacts =
                        (binding.addContactOrNumber.adapter as AutoCompleteTextViewAdapter).resultList
                    val selectedContact = currContacts[position]
                    addSelectedContact(selectedContact)
                }

                binding.addContactOrNumber.onTextChangeListener {
                    binding.confirmInsertedNumber.beVisibleIf(it.length > 2)
                }
            }
        }

        runOnUiThread {
            binding.confirmInsertedNumber.setOnClickListener {
                val number = binding.addContactOrNumber.value
                val phoneNumber = PhoneNumber(number, 0, "", number)
                val contact = SimpleContact(
                    rawId = number.hashCode(),
                    contactId = number.hashCode(),
                    name = number,
                    photoUri = "",
                    phoneNumbers = arrayListOf(phoneNumber),
                    birthdays = ArrayList(),
                    anniversaries = ArrayList()
                )
                addSelectedContact(contact)
            }
        }
    }

    private fun scrollToBottom() {
        binding.threadMessagesList.post {
            val adapter = getOrCreateThreadAdapter()
            val lastIndex = adapter.itemCount - 1
            if (lastIndex >= 0) {
                binding.threadMessagesList.scrollToPosition(lastIndex)
            }
        }
    }

    private fun setupScrollFab() {
        binding.threadMessagesList.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)
                val layoutManager = binding.threadMessagesList.layoutManager as LinearLayoutManager
                val lastVisibleItemPosition = layoutManager.findLastCompletelyVisibleItemPosition()
                val isCloseToBottom =
                    lastVisibleItemPosition >= getOrCreateThreadAdapter().itemCount - SCROLL_TO_BOTTOM_FAB_LIMIT
                if (isCloseToBottom) {
                    binding.scrollToBottomFab.hide()
                } else {
                    binding.scrollToBottomFab.show()
                }
            }
        })
    }

    private fun handleItemClick(any: Any) {
        when (any) {
            is Message -> {
                if (any.isScheduled) {
                    showScheduledMessageInfo(any)
                } else if (any.type == Telephony.Sms.MESSAGE_TYPE_FAILED) {
                    binding.messageHolder.threadTypeMessage.setText(any.body)
                    messageToResend = any.id
                    any.attachment?.attachments?.forEach { attachment ->
                        addAttachment(attachment.getUri())
                    }
                }
            }
            is ThreadError -> {
                binding.messageHolder.threadTypeMessage.setText(any.messageText)
                messageToResend = any.messageId
                val failedMessage = messages.firstOrNull { it.id == any.messageId }
                failedMessage?.attachment?.attachments?.forEach { attachment ->
                    addAttachment(attachment.getUri())
                }
            }
        }
    }

    private fun deleteMessages(
        messagesToRemove: List<Message>,
        toRecycleBin: Boolean,
        fromRecycleBin: Boolean,
    ) {
        val deletePosition = threadItems.indexOf(messagesToRemove.first())
        val currentMessages = messages
        currentMessages.removeAll(messagesToRemove.toSet())
        messages = currentMessages
        threadItems = gatherThreadItems()

        runOnUiThread {
            if (messages.isEmpty()) {
                finish()
            } else {
                getOrCreateThreadAdapter().apply {
                    updateMessages(threadItems, scrollPosition = deletePosition)
                    finishActMode()
                }
            }
        }

        messagesToRemove.forEach { message ->
            val messageId = message.id
            if (message.isScheduled) {
                deleteScheduledMessage(messageId)
                cancelScheduleSendPendingIntent(messageId)
            } else {
                if (toRecycleBin) {
                    moveMessageToRecycleBin(messageId)
                } else if (fromRecycleBin) {
                    restoreMessageFromRecycleBin(messageId)
                } else {
                    deleteMessage(messageId, message.isMMS, isSecureChat)
                }
            }
        }
        updateLastConversationMessage(threadId)

        // move all scheduled messages to a temporary thread when there are no real messages left
        if (messages.isNotEmpty() && messages.all { it.isScheduled }) {
            val scheduledMessage = messages.last()
            val fakeThreadId = generateRandomId()
            createTemporaryThread(scheduledMessage, fakeThreadId, conversation)
            updateScheduledMessagesThreadId(messages, fakeThreadId)
            threadId = fakeThreadId
        }
    }

    private fun fetchNextMessages() {
        if (messages.isEmpty() || allMessagesFetched || loadingOlderMessages) {
            if (allMessagesFetched) {
                getOrCreateThreadAdapter().apply {
                    val newList = currentList.toMutableList().apply {
                        removeAll { it is ThreadLoading }
                    }
                    updateMessages(
                        newMessages = newList as ArrayList<ThreadItem>,
                        scrollPosition = 0
                    )
                }
            }
            return
        }

        val firstItem = messages.first()
        val dateOfFirstItem = firstItem.date
        if (oldestMessageDate == dateOfFirstItem) {
            allMessagesFetched = true
            return
        }

        oldestMessageDate = dateOfFirstItem
        loadingOlderMessages = true

        ensureBackgroundThread {
            val olderMessages = getMessages(threadId, true, oldestMessageDate)
                .filter { message -> !messages.contains(message) }

            val currentMessages = messages
            currentMessages.addAll(0, olderMessages)
            messages = currentMessages
            allMessagesFetched = olderMessages.isEmpty()
            threadItems = gatherThreadItems()

            runOnUiThread {
                loadingOlderMessages = false
                val itemAtRefreshIndex = threadItems.indexOfFirst { it == firstItem }
                getOrCreateThreadAdapter().updateMessages(threadItems, itemAtRefreshIndex)
            }
        }
    }

    private fun loadConversation() {
        handlePermission(PERMISSION_READ_PHONE_STATE) { granted ->
            if (granted) {
                setupButtons()
                setupConversation()
                setupCachedMessages {
                    val searchedMessageId = intent.getLongExtra(SEARCHED_MESSAGE_ID, -1L)
                    intent.removeExtra(SEARCHED_MESSAGE_ID)
                    if (searchedMessageId != -1L) {
                        val index =
                            threadItems.indexOfFirst { (it as? Message)?.id == searchedMessageId }
                        if (index != -1) {
                            binding.threadMessagesList.smoothScrollToPosition(index)
                        }
                    }

                    setupThread()
                    setupScrollFab()
                }
            } else {
                finish()
            }
        }
    }

    private fun setupConversation() {
        ensureBackgroundThread {
            conversation = conversationsDB.getConversationWithThreadId(threadId)
        }
    }

    private fun setupButtons() = binding.apply {
        updateTextColors(threadHolder)
        val textColor = getProperTextColor()

        binding.messageHolder.apply {
//            threadSendButton.compoundDrawables.forEach {
//                it?.applyColorFilter(textColor)
//            }

            confirmManageContacts.applyColorFilter(textColor)
            threadAddAttachment.applyColorFilter(textColor)

            val properPrimaryColor = getProperPrimaryColor()
            threadMessagesFastscroller.updateColors(properPrimaryColor)

            threadCharacterCounter.beVisibleIf(config.showCharacterCounter)
            threadCharacterCounter.setTextSize(TypedValue.COMPLEX_UNIT_PX, getTextSize())

            threadTypeMessage.setTextSize(TypedValue.COMPLEX_UNIT_PX, getTextSize())
            threadSendButton.setOnClickListener {
                sendMessage()
            }

            threadSendButton.setOnLongClickListener {
                if (!isScheduledMessage) {
                    launchScheduleSendDialog()
                }
                true
            }

            threadSendButton.isClickable = false
            threadTypeMessage.onTextChangeListener {
                messageToResend = null
                checkSendMessageAvailability()
                val messageString = if (config.useSimpleCharacters) {
                    it.normalizeString()
                } else {
                    it
                }
                val messageLength = SmsMessage.calculateLength(messageString, false)
                @SuppressLint("SetTextI18n")

                threadCharacterCounter.text = "${messageLength[2]}/${messageLength[0]}"
            }

            if (config.sendOnEnter) {
                threadTypeMessage.inputType = EditorInfo.TYPE_TEXT_FLAG_CAP_SENTENCES
                threadTypeMessage.imeOptions = EditorInfo.IME_ACTION_SEND
                threadTypeMessage.setOnEditorActionListener { _, action, _ ->
                    if (action == EditorInfo.IME_ACTION_SEND) {
                        dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                        return@setOnEditorActionListener true
                    }
                    false
                }

                threadTypeMessage.setOnKeyListener { _, keyCode, event ->
                    if (keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_UP) {
                        sendMessage()
                        return@setOnKeyListener true
                    }
                    false
                }
            }

            confirmManageContacts.setOnClickListener {
                hideKeyboard()
                threadAddContacts.beGone()

                val numbers = HashSet<String>()
                participants.forEach { contact ->
                    contact.phoneNumbers.forEach {
                        numbers.add(it.normalizedNumber)
                    }
                }

                val newThreadId = getThreadId(numbers)

                if (threadId != newThreadId) {
                    hideKeyboard()
                    Intent(this@ThreadActivity, ThreadActivity::class.java).apply {
                        putExtra(THREAD_ID, newThreadId)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        startActivity(this)
                    }
                }
            }

            threadTypeMessage.setText(intent.getStringExtra(THREAD_TEXT))
            threadAddAttachment.setOnClickListener {
                if (attachmentPickerHolder.isVisible()) {
                    isAttachmentPickerVisible = false
                    showOrHideAttachmentPicker()
                    WindowCompat.getInsetsController(window, threadTypeMessage)
                        .show(WindowInsetsCompat.Type.ime())
                } else {
                    isAttachmentPickerVisible = true
                    showOrHideAdvancedMessageOptions(isSendShoutMode())
                    showOrHideAttachmentPicker()
                    WindowCompat.getInsetsController(window, threadTypeMessage)
                        .hide(WindowInsetsCompat.Type.ime())
                }
                window.decorView.requestApplyInsets()
            }

            if (intent.extras?.containsKey(THREAD_ATTACHMENT_URI) == true) {
                val uri = Uri.parse(intent.getStringExtra(THREAD_ATTACHMENT_URI))
                addAttachment(uri)
            } else if (intent.extras?.containsKey(THREAD_ATTACHMENT_URIS) == true) {
                (intent.getSerializableExtra(THREAD_ATTACHMENT_URIS) as? ArrayList<Uri>)?.forEach {
                    addAttachment(it)
                }
            }
            scrollToBottomFab.setOnClickListener {
                scrollToBottom()
            }
            scrollToBottomFab.backgroundTintList = ColorStateList.valueOf(getBottomBarColor())
            scrollToBottomFab.applyColorFilter(textColor)
        }

        setupScheduleSendUi()
    }

    private fun askForExactAlarmPermissionIfNeeded(callback: () -> Unit = {}) {
        if (isSPlus()) {
            val alarmManager: AlarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
            if (alarmManager.canScheduleExactAlarms()) {
                callback()
            } else {
                PermissionRequiredDialog(
                    activity = this,
                    textId = org.fossify.commons.R.string.allow_alarm_scheduled_messages,
                    positiveActionCallback = {
                        openRequestExactAlarmSettings(BuildConfig.APPLICATION_ID)
                    },
                )
            }
        } else {
            callback()
        }
    }

    private fun setupAttachmentSizes() {
        messages.filter { it.attachment != null }.forEach { message ->
            message.attachment!!.attachments.forEach {
                try {
                    if (it.mimetype.startsWith("image/")) {
                        val fileOptions = BitmapFactory.Options()
                        fileOptions.inJustDecodeBounds = true
                        BitmapFactory.decodeStream(
                            contentResolver.openInputStream(it.getUri()),
                            null,
                            fileOptions
                        )
                        it.width = fileOptions.outWidth
                        it.height = fileOptions.outHeight
                    } else if (it.mimetype.startsWith("video/")) {
                        val metaRetriever = MediaMetadataRetriever()
                        metaRetriever.setDataSource(this, it.getUri())
                        it.width = metaRetriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
                        )!!.toInt()
                        it.height = metaRetriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
                        )!!.toInt()
                    }

                    if (it.width < 0) {
                        it.width = 0
                    }

                    if (it.height < 0) {
                        it.height = 0
                    }
                } catch (ignored: Exception) {
                }
            }
        }
    }

    private fun setupParticipants() {
        if (participants.isEmpty()) {
            participants = if (messages.isEmpty()) {
                val intentNumbers = getPhoneNumbersFromIntent()
                val participants = getThreadParticipants(threadId, null)
                fixParticipantNumbers(participants, intentNumbers)
            } else {
                messages.first().participants
            }
            runOnUiThread {
                maybeDisableShortCodeReply()
            }
        }
    }

    private fun isSpecialNumber(): Boolean {
        val addresses = participants.getAddresses()
        return addresses.any { isShortCodeWithLetters(it) }
    }

    private fun maybeDisableShortCodeReply() {
        if (isSpecialNumber() && !isRecycleBin) {
            binding.messageHolder.threadTypeMessage.text?.clear()
            binding.messageHolder.root.beGone()
            binding.shortCodeHolder.root.beVisible()
            val textColor = getProperTextColor()
            binding.shortCodeHolder.replyDisabledText.setTextColor(textColor)
            binding.shortCodeHolder.replyDisabledInfo.apply {
                applyColorFilter(textColor)
                setOnClickListener {
                    InvalidNumberDialog(
                        activity = this@ThreadActivity,
                        text = getString(R.string.invalid_short_code_desc)
                    )
                }
                tooltipText = getString(org.fossify.commons.R.string.more_info)
            }
        }
    }

    private fun setupThreadTitle() {
        val title = conversation?.title ?: participants.getThreadTitle()
        binding.threadToolbar.title = getSecureAwareTitleFromBaseTitle(title, isSecureChat)
    }

    @SuppressLint("MissingPermission")
    private fun setupSIMSelector() {
        val availableSIMs = subscriptionManagerCompat().activeSubscriptionInfoList ?: return
        if (availableSIMs.size > 1) {
            availableSIMs.forEachIndexed { index, subscriptionInfo ->
                var label = subscriptionInfo.displayName?.toString() ?: ""
                if (subscriptionInfo.number?.isNotEmpty() == true) {
                    label += " (${subscriptionInfo.number})"
                }
                val simCard = SIMCard(index + 1, subscriptionInfo.subscriptionId, label)
                availableSIMCards.add(simCard)
            }

            val numbers = ArrayList<String>()
            participants.forEach { contact ->
                contact.phoneNumbers.forEach {
                    numbers.add(it.normalizedNumber)
                }
            }

            if (numbers.isEmpty()) {
                return
            }

            currentSIMCardIndex = getProperSimIndex(availableSIMs, numbers)
            binding.messageHolder.threadSelectSimIcon.applyColorFilter(getProperTextColor())
            binding.messageHolder.threadSelectSimIcon.beVisible()
            binding.messageHolder.threadSelectSimNumber.beVisible()

            if (availableSIMCards.isNotEmpty()) {
                binding.messageHolder.threadSelectSimIcon.setOnClickListener {
                    currentSIMCardIndex = (currentSIMCardIndex + 1) % availableSIMCards.size
                    val currentSIMCard = availableSIMCards[currentSIMCardIndex]
                    @SuppressLint("SetTextI18n")
                    binding.messageHolder.threadSelectSimNumber.text = currentSIMCard.id.toString()
                    val currentSubscriptionId = currentSIMCard.subscriptionId
                    numbers.forEach {
                        config.saveUseSIMIdAtNumber(it, currentSubscriptionId)
                    }
                    toast(currentSIMCard.label)
                }
            }

            binding.messageHolder.threadSelectSimNumber.setTextColor(
                getProperTextColor().getContrastColor()
            )
            try {
                @SuppressLint("SetTextI18n")
                binding.messageHolder.threadSelectSimNumber.text =
                    (availableSIMCards[currentSIMCardIndex].id).toString()
            } catch (e: Exception) {
                showErrorToast(e)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getProperSimIndex(
        availableSIMs: MutableList<SubscriptionInfo>,
        numbers: List<String>,
    ): Int {
        val userPreferredSimId = config.getUseSIMIdAtNumber(numbers.first())
        val userPreferredSimIdx =
            availableSIMs.indexOfFirstOrNull { it.subscriptionId == userPreferredSimId }

        val lastMessage = messages.lastOrNull()
        val senderPreferredSimIdx = if (lastMessage?.isReceivedMessage() == true) {
            availableSIMs.indexOfFirstOrNull { it.subscriptionId == lastMessage.subscriptionId }
        } else {
            null
        }

        val defaultSmsSubscriptionId = SmsManager.getDefaultSmsSubscriptionId()
        val systemPreferredSimIdx = if (defaultSmsSubscriptionId >= 0) {
            availableSIMs.indexOfFirstOrNull { it.subscriptionId == defaultSmsSubscriptionId }
        } else {
            null
        }

        return userPreferredSimIdx ?: senderPreferredSimIdx ?: systemPreferredSimIdx ?: 0
    }

    private fun tryBlocking() {
        if (isOrWasThankYouInstalled()) {
            blockNumber()
        } else {
            FeatureLockedDialog(this) { }
        }
    }

    private fun blockNumber() {
        val numbers = participants.getAddresses()
        val numbersString = TextUtils.join(", ", numbers)
        val question = String.format(
            resources.getString(org.fossify.commons.R.string.block_confirmation),
            numbersString
        )

        ConfirmationDialog(this, question) {
            ensureBackgroundThread {
                numbers.forEach {
                    addBlockedNumber(it)
                }
                refreshMessages()
                finish()
            }
        }
    }

    private fun askConfirmDelete() {
        val confirmationMessage = R.string.delete_whole_conversation_confirmation
        ConfirmationDialog(this, getString(confirmationMessage)) {
            ensureBackgroundThread {
                if (isRecycleBin) {
                    emptyMessagesRecycleBinForConversation(threadId)
                } else {
                    lifecycleScope.launch(Dispatchers.IO) {
                        if (isSecureChat) {
                            require(conversation != null)
                            applicationContext.deleteSecureConversation(conversation!!)
                        }
                        else {
                            deleteConversationByThreadId(threadId, conversation)
                        }
                    }
                }
                runOnUiThread {
                    refreshMessages()
                    finish()
                }
            }
        }
    }

    private fun askConfirmRestoreAll() {
        ConfirmationDialog(this, getString(R.string.restore_confirmation)) {
            ensureBackgroundThread {
                restoreAllMessagesFromRecycleBinForConversation(threadId)
                runOnUiThread {
                    refreshMessages()
                    finish()
                }
            }
        }
    }

    private fun archiveConversation() {
        ensureBackgroundThread {
            try {
                updateConversationArchivedStatus(threadId, true, isSecureChat)
            } catch (e: Exception) {
                runOnUiThread { showErrorToast(e) }
                return@ensureBackgroundThread
            }

            runOnUiThread {
                toast(R.string.conversation_archived)
                finish()
            }
        }
    }

    private fun unarchiveConversation() {
        ensureBackgroundThread {
            updateConversationArchivedStatus(threadId, false, isSecureChat)
            runOnUiThread {
                refreshMessages()
                finish()
            }
        }
    }

    private fun dialNumber() {
        val phoneNumber = participants.first().phoneNumbers.first().normalizedNumber
        dialNumber(phoneNumber)
    }

    private fun managePeople() {
        if (binding.threadAddContacts.isVisible()) {
            hideKeyboard()
            binding.threadAddContacts.beGone()
        } else {
            showSelectedContacts()
            binding.threadAddContacts.beVisible()
            binding.addContactOrNumber.requestFocus()
            showKeyboard(binding.addContactOrNumber)
        }
    }

    private fun showSelectedContacts() {
        val properPrimaryColor = getProperPrimaryColor()

        val views = ArrayList<View>()
        participants.forEach { contact ->
            ItemSelectedContactBinding.inflate(layoutInflater).apply {
                val selectedContactBg =
                    AppCompatResources.getDrawable(
                        this@ThreadActivity,
                        R.drawable.item_selected_contact_background
                    )
                (selectedContactBg as LayerDrawable).findDrawableByLayerId(R.id.selected_contact_bg)
                    .applyColorFilter(properPrimaryColor)
                selectedContactHolder.background = selectedContactBg

                selectedContactName.text = contact.name
                selectedContactName.setTextColor(properPrimaryColor.getContrastColor())
                selectedContactRemove.applyColorFilter(properPrimaryColor.getContrastColor())

                selectedContactRemove.setOnClickListener {
                    if (contact.rawId != participants.first().rawId) {
                        removeSelectedContact(contact.rawId)
                    }
                }
                views.add(root)
            }
        }
        showSelectedContact(views)
    }

    private fun addSelectedContact(contact: SimpleContact) {
        binding.addContactOrNumber.setText("")
        if (participants.map { it.rawId }.contains(contact.rawId)) {
            return
        }

        participants.add(contact)
        showSelectedContacts()
        updateMessageType()
    }

    private fun markAsUnread() {
        ensureBackgroundThread {
            conversationsDB.markUnread(threadId)
            markThreadMessagesUnread(threadId)
            runOnUiThread {
                finish()
                bus?.post(Events.RefreshMessages())
            }
        }
    }

    private fun addNumberToContact() {
        val phoneNumber =
            participants.firstOrNull()?.phoneNumbers?.firstOrNull()?.normalizedNumber ?: return
        Intent().apply {
            action = Intent.ACTION_INSERT_OR_EDIT
            type = "vnd.android.cursor.item/contact"
            putExtra(KEY_PHONE, phoneNumber)
            launchActivityIntent(this)
        }
    }

    private fun renameConversation() {
        RenameConversationDialog(this, conversation!!) { title ->
            ensureBackgroundThread {
                conversation = renameConversation(conversation!!, newTitle = title)
                runOnUiThread {
                    setupThreadTitle()
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun gatherThreadItems(): ArrayList<ThreadItem> {
        val items = ArrayList<ThreadItem>()
        if (isSecureChat) {
            items.add(ThreadItem.ThreadSecureHeader(0L))
        }
        else {
            items.add(ThreadItem.ThreadInsecureHeader(1L))
        }

        if (isFinishing) {
            return items
        }

        val subscriptionIdToSimId = HashMap<Int, String>()
        subscriptionIdToSimId[-1] = "?"
        subscriptionManagerCompat().activeSubscriptionInfoList?.forEachIndexed { index, subscriptionInfo ->
            subscriptionIdToSimId[subscriptionInfo.subscriptionId] = "${index + 1}"
        }

        var prevDateTime = 0
        var prevSIMId = -2
        var hadUnreadItems = false

        val messagesReadyForRecyclerView = if (isSecureChat) {
            viewModel.shouts.value.sortedBy { it.date }.map { it.toMessage() }
        } else {
            messages.sortedBy { it.date }
        }

        val cnt = messagesReadyForRecyclerView.size

        for (i in 0 until cnt) {
            val message = messagesReadyForRecyclerView.getOrNull(i) ?: continue
            // do not show the date/time above every message, only if the difference between the 2 messages is at least MIN_DATE_TIME_DIFF_SECS,
            // or if the message is sent from a different SIM
            val isSentFromDifferentKnownSIM =
                prevSIMId != -1 && message.subscriptionId != -1 && prevSIMId != message.subscriptionId

            if (message.date - prevDateTime > MIN_DATE_TIME_DIFF_SECS || isSentFromDifferentKnownSIM) {
                val simCardID = subscriptionIdToSimId[message.subscriptionId] ?: "?"
                items.add(ThreadDateTime(message.date, simCardID, isChatMessageAShout(message)))
                prevDateTime = message.date
            }

            items.add(message)

            if (message.type == Telephony.Sms.MESSAGE_TYPE_FAILED) {
                items.add(ThreadError(message.id, message.body))
            }

            if (message.type == Telephony.Sms.MESSAGE_TYPE_OUTBOX) {
                items.add(ThreadSending(message.id))
            }

            if (!message.read) {
                hadUnreadItems = true
                ensureBackgroundThread {
                    if (!isSecureChat) {
                        markMessageRead(message.id, message.isMMS)
                    }
                    else {
                        shoutsDb.markRead(message.id) // TODO: Phone number instead?
                    }
                    conversationsDB.markRead(threadId)
                }
            }

            if (i == cnt - 1 && (message.type == Telephony.Sms.MESSAGE_TYPE_SENT)) {
                items.add(
                    ThreadSent(
                        messageId = message.id,
                        delivered = message.status == Telephony.Sms.STATUS_COMPLETE
                    )
                )
            }
            prevSIMId = message.subscriptionId
        }

        if (hadUnreadItems) {
            bus?.post(Events.RefreshMessages())
        }

        if (!allMessagesFetched && messages.size >= MESSAGES_LIMIT && !isSecureChat && loadingOlderMessages) {
            val threadLoading = ThreadLoading(generateRandomId())
            items.add(0, threadLoading)
        }

        viewModel.incomingProgressBarStates.value?.also { states ->
            states.forEach {
                items.add(
                    ThreadItem.ThreadIncomingProgress(
                        it.id,
                        it.numPartsReceived,
                        it.numTotalParts,
                        it.isFinalizing
                    )
                )
            }
        }

        viewModel.outgoingProgressBarState.value?.also { states ->
            states.forEach {
                if (!it.isFinished || !it.isCanceled) {
                    items.add(
                        ThreadItem.ThreadOutgoingProgress(it.id, it.numPartsSent, it.numTotalParts, it.isCanceled)
                    )
                }
            }
        }

        return items
    }

    private fun launchActivityForResult(
        intent: Intent,
        requestCode: Int,
        @StringRes error: Int = org.fossify.commons.R.string.no_app_found,
    ) {
        hideKeyboard()
        try {
            startActivityForResult(intent, requestCode)
        } catch (e: ActivityNotFoundException) {
            showErrorToast(getString(error))
        } catch (e: Exception) {
            showErrorToast(e)
        }
    }

    private fun getAttachmentsDir(): File {
        return File(cacheDir, "attachments").apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    private fun launchCapturePhotoIntent() {
        val imageFile = File.createTempFile("attachment_", ".jpg", getAttachmentsDir())
        capturedImageUri = getMyFileUri(imageFile)
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, capturedImageUri)
        }
        launchActivityForResult(intent, CAPTURE_PHOTO_INTENT)
    }

    private fun launchCaptureVideoIntent() {
        val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE)
        launchActivityForResult(intent, CAPTURE_VIDEO_INTENT)
    }

    private fun launchCaptureAudioIntent() {
        val intent = Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION)
        launchActivityForResult(intent, CAPTURE_AUDIO_INTENT)
    }

    private fun launchGetContentIntent(mimeTypes: Array<String>, requestCode: Int) {
        Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
            launchActivityForResult(this, requestCode)
        }
    }


    private fun launchPickContactIntent() {
        Intent(Intent.ACTION_PICK).apply {
            type = ContactsContract.Contacts.CONTENT_TYPE
            launchActivityForResult(this, PICK_CONTACT_INTENT)
        }
    }

    private fun addContactAttachment(contactUri: Uri) {
        ensureBackgroundThread {
            val contact = ContactsHelper(this).getContactFromUri(contactUri)
            if (contact != null) {
                val outputFile = File(getAttachmentsDir(), "${contact.contactId}.vcf")
                val outputStream = outputFile.outputStream()

                VcfExporter().exportContacts(
                    activity = this,
                    outputStream = outputStream,
                    contacts = arrayListOf(contact),
                    showExportingToast = false,
                ) {
                    if (it == ExportResult.EXPORT_OK) {
                        val vCardUri = getMyFileUri(outputFile)
                        runOnUiThread {
                            addAttachment(vCardUri)
                        }
                    } else {
                        toast(org.fossify.commons.R.string.unknown_error_occurred)
                    }
                }
            } else {
                toast(org.fossify.commons.R.string.unknown_error_occurred)
            }
        }
    }

    private fun getAttachmentsAdapter(): AttachmentsAdapter? {
        val adapter = binding.messageHolder.threadAttachmentsRecyclerview.adapter
        return adapter as? AttachmentsAdapter
    }

    private fun getAttachmentSelections() = getAttachmentsAdapter()?.attachments ?: emptyList()

    private fun addAttachment(uri: Uri) {
        val id = uri.toString()
        if (getAttachmentSelections().any { it.id == id }) {
            toast(R.string.duplicate_item_warning)
            return
        }

        val mimeType = if (isSecureChat) { "images/webp" } else contentResolver.getType(uri)

        if (mimeType == null) {
            toast(org.fossify.commons.R.string.unknown_error_occurred)
            return
        }
        val isImage = mimeType.isImageMimeType()
        val isGif = mimeType.isGifMimeType()
        if (isGif || !isImage) {
            // is it assumed that images will always be compressed below the max MMS size limit
            val fileSize = getFileSizeFromUri(uri)
            val mmsFileSizeLimit = config.mmsFileSizeLimit
            if (mmsFileSizeLimit != FILE_SIZE_NONE && fileSize > mmsFileSizeLimit) {
                toast(R.string.attachment_sized_exceeds_max_limit, length = Toast.LENGTH_LONG)
                return
            }
        }

        var adapter = getAttachmentsAdapter()
        if (adapter == null) {
            adapter = AttachmentsAdapter(
                activity = this,
                recyclerView = binding.messageHolder.threadAttachmentsRecyclerview,
                onAttachmentsRemoved = {
                    binding.messageHolder.threadAttachmentsRecyclerview.beGone()
                    checkSendMessageAvailability()
                },
                onReady = { checkSendMessageAvailability() }
            )
            binding.messageHolder.threadAttachmentsRecyclerview.adapter = adapter
        }

        binding.messageHolder.threadAttachmentsRecyclerview.beVisible()
        val attachment = AttachmentSelection(
            id = id,
            uri = uri,
            mimetype = mimeType,
            filename = getFilenameFromUri(uri),
            isPending = isImage && !isGif
        )
        adapter.addAttachment(attachment)
        checkSendMessageAvailability()
    }

    private fun saveAttachment(resultData: Intent) {
        val takeFlags =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        applicationContext.contentResolver.takePersistableUriPermission(
            resultData.data!!,
            takeFlags
        )
        var inputStream: InputStream? = null
        var outputStream: OutputStream? = null
        try {
            inputStream = contentResolver.openInputStream(Uri.parse(lastAttachmentUri))
            outputStream =
                contentResolver.openOutputStream(Uri.parse(resultData.dataString!!), "rwt")
            inputStream!!.copyTo(outputStream!!)
            outputStream.flush()
            toast(org.fossify.commons.R.string.file_saved)
        } catch (e: Exception) {
            showErrorToast(e)
        } finally {
            inputStream?.close()
            outputStream?.close()
        }
        lastAttachmentUri = null
    }

    private fun checkSendMessageAvailability() {
        binding.messageHolder.apply {
            if (threadTypeMessage.text!!.isNotEmpty() || (getAttachmentSelections().isNotEmpty() && !getAttachmentSelections().any { it.isPending })) {
                threadSendButton.apply {
                    isEnabled = true
                    isClickable = true
                    alpha = 0.9f
                }
            } else {
                threadSendButton.apply {
                    isEnabled = false
                    isClickable = false
                    alpha = 0.4f
                }
            }
        }

        updateMessageType()
    }

    private fun sendMessage() {
        var text = binding.messageHolder.threadTypeMessage.value
        if (text.isEmpty() && getAttachmentSelections().isEmpty()) {
            showErrorToast(getString(org.fossify.commons.R.string.unknown_error_occurred))
            return
        }

        text = removeDiacriticsIfNeeded(text)

        val subscriptionId = availableSIMCards.getOrNull(currentSIMCardIndex)?.subscriptionId
            ?: SmsManager.getDefaultSmsSubscriptionId()

        if (isScheduledMessage) {
            sendScheduledMessage(text, subscriptionId)
        } else {
            sendImmediateMessage(text, subscriptionId)
        }

        scrollToBottom()

    }

    private fun sendScheduledMessage(text: String, subscriptionId: Int) {
        if (scheduledDateTime.millis < System.currentTimeMillis() + 1000L) {
            toast(R.string.must_pick_time_in_the_future)
            launchScheduleSendDialog(scheduledDateTime)
            return
        }

        refreshedSinceSent = false
        try {
            ensureBackgroundThread {
                val messageId = scheduledMessage?.id ?: generateRandomId()
                val message = buildScheduledMessage(text, subscriptionId, messageId)
                if (messages.isEmpty()) {
                    // create a temporary thread until a real message is sent
                    threadId = message.threadId
                    createTemporaryThread(message, message.threadId, conversation)
                }
                val conversation = conversationsDB.getConversationWithThreadId(threadId)
                if (conversation != null) {
                    val nowSeconds = (System.currentTimeMillis() / 1000).toInt()
                    conversationsDB.insertOrUpdate(
                        conversation.copy(
                            date = nowSeconds,
                            snippet = message.body
                        )
                    )
                }
                scheduleMessage(message)
                insertOrUpdateMessage(message)

                runOnUiThread {
                    clearCurrentMessage()
                    hideScheduleSendUi()
                    scheduledMessage = null
                }
            }
        } catch (e: Exception) {
            showErrorToast(
                e.localizedMessage ?: getString(org.fossify.commons.R.string.unknown_error_occurred)
            )
        }
    }

    private fun showSMSBurstWarning(text: String, subId: Int) {
        lifecycleScope.launch(Dispatchers.Main) {
            ConfirmationDialog(
                activity = this@ThreadActivity,
                message = "Are you sure you want to send approximately $estimateTotalNumMessagesForShout SMS messages?",
                messageId = R.string.send_many_messages_confirmation,
                positive = org.fossify.commons.R.string.yes,
                negative = org.fossify.commons.R.string.no
            ) {
                lifecycleScope.launch(Dispatchers.Default) {
                    proceedWithSendingImmediateMessage(text, subId)
                }
            }
        }
    }

    private fun sendImmediateMessage(text: String, subscriptionId: Int) {
        if (isPotentiallyALargeSMSBurst) {
            showSMSBurstWarning(text, subscriptionId)
        }
        else {
            proceedWithSendingImmediateMessage(text, subscriptionId)
        }
        return
    }

    private fun proceedWithSendingImmediateMessage(text: String, subscriptionId: Int) {
        if (!applicationContext.outgoingSecureMessageUtils.hasSmsSendingAccess()) {
            ensureSmsSendingAccess {
                proceedWithSendingImmediateMessage(text, subscriptionId)
            }
            return
        }

        lifecycleScope.launch {

            val addresses = participants.getAddresses()
            val attachments = buildMessageAttachments()

            try {
                refreshedSinceSent = false

                withContext(Dispatchers.IO) {
                    outgoingSecureMessageUtils.sendMessageNormallyOrSecurely(
                        text, addresses.toSet(), subscriptionId, attachments, messageToResend, shouldUserSendAsShout()
                    )
                    withContext(Dispatchers.Main) {
                        scrollToBottom()
                    }
                }

                ensureBackgroundThread {
                    val messageIds = messages.map { it.id }
                    val messages = getMessages(
                        threadId = threadId,
                        getImageResolutions = true,
                        limit = maxOf(1, attachments.size)
                    )
                        .filter { it.id !in messageIds }
                    for (message in messages) {
                        insertOrUpdateMessage(message)
                    }
                }
                clearCurrentMessage()

            } catch (e: Exception) {
                if (e !is android.util.AndroidRuntimeException) {
                    showErrorToast(e)
                }
            } catch (e: Error) {
                showErrorToast(
                    e.localizedMessage ?: getString(org.fossify.commons.R.string.unknown_error_occurred)
                )
            }
        }
        return
    }

    private fun ensureSmsSendingAccess(onGranted: () -> Unit) {
        runOnUiThread {
            BottomSheetSmsDefault().apply {
                completionHandler = {
                    if (hasDefaultSmsRole()) {
                        requestSmsPermissions(onGranted)
                    } else {
                        finish()
                    }
                }
            }.show(supportFragmentManager, "ThreadDefaultSmsBottomSheet")
        }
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
                onGranted()
            }
        }
    }

    private fun hasDefaultSmsRole(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(this) == packageName
        }

    private fun clearCurrentMessage() {
        binding.messageHolder.threadTypeMessage.setText("")
        getAttachmentsAdapter()?.clear()
        estimatedNumMessagesForShoutAttachment = 0
        checkSendMessageAvailability()
    }

    private fun insertOrUpdateMessage(message: Message) {
        val currentMessages = messages
        if (currentMessages.map { it.id }.contains(message.id)) {
            val messageToReplace = currentMessages.find { it.id == message.id }
            currentMessages[currentMessages.indexOf(messageToReplace)] = message
        } else {
            currentMessages.add(message)
        }
        messages = currentMessages

        val newItems = gatherThreadItems()
        runOnUiThread {
            getOrCreateThreadAdapter().updateMessages(newItems, newItems.lastIndex)
            scrollToBottom()
            if (!refreshedSinceSent) {
                refreshMessages()
            }
        }
        messagesDb.insertOrUpdate(message)
        updateConversationArchivedStatus(message.threadId, false)
    }

    // show selected contacts, properly split to new lines when appropriate
    // based on https://stackoverflow.com/a/13505029/1967672
    private fun showSelectedContact(views: ArrayList<View>) {
        binding.selectedContacts.removeAllViews()
        var newLinearLayout = LinearLayout(this)
        newLinearLayout.layoutParams =
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        newLinearLayout.orientation = LinearLayout.HORIZONTAL

        val sideMargin =
            (binding.selectedContacts.layoutParams as RelativeLayout.LayoutParams).leftMargin
        val mediumMargin = resources.getDimension(org.fossify.commons.R.dimen.medium_margin).toInt()
        val parentWidth = realScreenSize.x - sideMargin * 2
        val firstRowWidth =
            parentWidth - resources.getDimension(org.fossify.commons.R.dimen.normal_icon_size)
                .toInt() + sideMargin / 2
        var widthSoFar = 0
        var isFirstRow = true

        for (i in views.indices) {
            val layout = LinearLayout(this)
            layout.orientation = LinearLayout.HORIZONTAL
            layout.gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            layout.layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)
            views[i].measure(0, 0)

            var params = LayoutParams(views[i].measuredWidth, LayoutParams.WRAP_CONTENT)
            params.setMargins(0, 0, mediumMargin, 0)
            layout.addView(views[i], params)
            layout.measure(0, 0)
            widthSoFar += views[i].measuredWidth + mediumMargin

            val checkWidth = if (isFirstRow) firstRowWidth else parentWidth
            if (widthSoFar >= checkWidth) {
                isFirstRow = false
                binding.selectedContacts.addView(newLinearLayout)
                newLinearLayout = LinearLayout(this)
                newLinearLayout.layoutParams =
                    LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
                newLinearLayout.orientation = LinearLayout.HORIZONTAL
                params = LayoutParams(layout.measuredWidth, layout.measuredHeight)
                params.topMargin = mediumMargin
                newLinearLayout.addView(layout, params)
                widthSoFar = layout.measuredWidth
            } else {
                if (!isFirstRow) {
                    (layout.layoutParams as LayoutParams).topMargin = mediumMargin
                }
                newLinearLayout.addView(layout)
            }
        }
        binding.selectedContacts.addView(newLinearLayout)
    }

    private fun removeSelectedContact(id: Int) {
        participants =
            participants.filter { it.rawId != id }.toMutableList() as ArrayList<SimpleContact>
        showSelectedContacts()
        updateMessageType()
    }

    private fun getBasicPhoneNumberFromIntent(): String? {
        return intent.getStringExtra(EXTRA_PHONE_NUMBER)
    }

    private fun getSafePhoneNumberFromIntent(): E164PhoneNumber? {
        val rawPhone = getBasicPhoneNumberFromIntent() ?: return null
        return phoneNumberUtils.standardizeIntoE164(rawPhone)
    }

    private fun getPhoneNumbersFromIntent(): ArrayList<String> {
        val numberFromIntent = intent.getStringExtra(THREAD_NUMBER)
        val numbers = ArrayList<String>()

        if (numberFromIntent != null) {
            if (numberFromIntent.startsWith('[') && numberFromIntent.endsWith(']')) {
                val type = object : TypeToken<List<String>>() {}.type
                numbers.addAll(Gson().fromJson(numberFromIntent, type))
            } else {
                numbers.add(numberFromIntent)
            }
        }
        return numbers
    }

    private fun fixParticipantNumbers(
        participants: ArrayList<SimpleContact>,
        properNumbers: ArrayList<String>,
    ): ArrayList<SimpleContact> {
        for (number in properNumbers) {
            for (participant in participants) {
                participant.phoneNumbers = participant.phoneNumbers.map {
                    val numberWithoutPlus = number.replace("+", "")
                    if (numberWithoutPlus == it.normalizedNumber.trim()) {
                        if (participant.name == it.normalizedNumber) {
                            participant.name = number
                        }
                        PhoneNumber(number, 0, "", number)
                    } else {
                        PhoneNumber(it.normalizedNumber, 0, "", it.normalizedNumber)
                    }
                } as ArrayList<PhoneNumber>
            }
        }

        return participants
    }

    fun saveMMS(mimeType: String, path: String) {
        hideKeyboard()
        lastAttachmentUri = path
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            type = mimeType
            addCategory(Intent.CATEGORY_OPENABLE)
            putExtra(Intent.EXTRA_TITLE, path.split("/").last())
            launchActivityForResult(
                intent = this,
                requestCode = PICK_SAVE_FILE_INTENT,
                error = org.fossify.commons.R.string.system_service_disabled
            )
        }
    }



    fun refreshMessages() {
        if (isRecycleBin) {
            return
        }

        refreshedSinceSent = true
        allMessagesFetched = false
        oldestMessageDate = -1

        if (isActivityVisible) {
            notificationManager.cancel(threadId.hashCode())
        }

        val lastMaxId = messages.filterNot { it.isScheduled }.maxByOrNull { it.id }?.id ?: 0L
        val newThreadId = getThreadId(participants.getAddresses().toSet())

        val newMessages =
            getMessages(newThreadId, getImageResolutions = true, includeScheduledMessages = false)

        val newMaxId = newMessages.filterNot { it.isScheduled }.maxByOrNull { it.id }?.id ?: 0L
        val hasNewMessages = newMaxId > lastMaxId

        if (messages.isNotEmpty() && messages.all { it.isScheduled } && newMessages.isNotEmpty()) {
            // update scheduled messages with real thread id
            threadId = newThreadId
            updateScheduledMessagesThreadId(
                messages = messages.filter { it.threadId != threadId },
                newThreadId = threadId
            )
        }

        ensureBackgroundThread {
            messages = newMessages.apply {
                val scheduledMessages = messagesDb.getScheduledThreadMessages(threadId)
                    .filterNot { it.isScheduled && it.millis() < System.currentTimeMillis() }
                addAll(scheduledMessages)
                if (config.useRecycleBin) {
                    val recycledMessages = messagesDb.getThreadMessagesFromRecycleBin(threadId).toSet()
                    removeAll(recycledMessages)
                }
            }

            messages.filter { !it.isScheduled && !it.isReceivedMessage() && it.id > lastMaxId }
                .forEach { latestMessage ->
                    messagesDb.insertOrIgnore(latestMessage)
                }

        }

        setupAdapterAndUpdateMessages(scrollToBottom = hasNewMessages)
        runOnUiThread {
            setupSIMSelector()
        }
    }

    private fun isMmsMessage(text: String): Boolean {
        val isGroupMms = participants.size > 1 && config.sendGroupMessageMMS
        val isLongMmsMessage = isLongMmsMessage(text)
        return getAttachmentSelections().isNotEmpty() || isGroupMms || isLongMmsMessage
    }

    private fun updateMessageType() {
//        val text = binding.messageHolder.threadTypeMessage.text.toString()
//        val stringId = if (isMmsMessage(text) && !isSendShoutMode()) {
//            R.string.mms
//        } else {
//            R.string.sms
//        }
    }

    private fun showScheduledMessageInfo(message: Message) {
        val items = arrayListOf(
            RadioItem(TYPE_EDIT, getString(R.string.update_message)),
            RadioItem(TYPE_SEND, getString(R.string.send_now)),
            RadioItem(TYPE_DELETE, getString(org.fossify.commons.R.string.delete))
        )
        RadioGroupDialog(
            activity = this,
            items = items,
            titleId = R.string.scheduled_message
        ) { any ->
            when (any as Int) {
                TYPE_DELETE -> cancelScheduledMessageAndRefresh(message.id)
                TYPE_EDIT -> editScheduledMessage(message)
                TYPE_SEND -> {
                    val currentMessages = messages
                    currentMessages.removeAll { message.id == it.id }
                    messages = currentMessages
                    extractAttachments(message)
                    sendImmediateMessage(message.body, message.subscriptionId)
                    cancelScheduledMessageAndRefresh(message.id)
                }
            }
        }
    }

    private fun extractAttachments(message: Message) {
        val messageAttachment = message.attachment
        if (messageAttachment != null) {
            for (attachment in messageAttachment.attachments) {
                addAttachment(attachment.getUri())
            }
        }
    }

    private fun editScheduledMessage(message: Message) {
        scheduledMessage = message
        clearCurrentMessage()
        binding.messageHolder.threadTypeMessage.setText(message.body)
        extractAttachments(message)
        scheduledDateTime = DateTime(message.millis())
        showScheduleMessageDialog()
    }

    private fun cancelScheduledMessageAndRefresh(messageId: Long) {
        ensureBackgroundThread {
            deleteScheduledMessage(messageId)
            cancelScheduleSendPendingIntent(messageId)
            refreshMessages()
        }
    }

    private fun launchScheduleSendDialog(originalDateTime: DateTime? = null) {
        askForExactAlarmPermissionIfNeeded {
            ScheduleMessageDialog(this, originalDateTime) { newDateTime ->
                if (newDateTime != null) {
                    scheduledDateTime = newDateTime
                    showScheduleMessageDialog()
                }
            }
        }
    }

    private fun setupScheduleSendUi() = binding.messageHolder.apply {
        //
    }

    private fun showScheduleMessageDialog() {
        isScheduledMessage = true
//        updateSendButtonDrawable()
//        binding.messageHolder.scheduledMessageHolder.beVisible()

        val dateTime = scheduledDateTime
        val millis = dateTime.millis
    }

    private fun hideScheduleSendUi() {
        isScheduledMessage = false
//        updateSendButtonDrawable()
    }

    private fun buildScheduledMessage(text: String, subscriptionId: Int, messageId: Long): Message {
        val threadId = if (messages.isEmpty()) messageId else threadId
        return Message(
            id = messageId,
            body = text,
            type = MESSAGE_TYPE_QUEUED,
            status = STATUS_NONE,
            participants = participants,
            date = (scheduledDateTime.millis / 1000).toInt(),
            read = false,
            threadId = threadId,
            isMMS = isMmsMessage(text),
            attachment = MessageAttachment(messageId, text, buildMessageAttachments(messageId)),
            senderPhoneNumber = "",
            senderName = "",
            senderPhotoUri = "",
            subscriptionId = subscriptionId,
            isScheduled = true
        )
    }

    private fun buildMessageAttachments(messageId: Long = -1L) = getAttachmentSelections()
        .map { Attachment(null, messageId, it.uri.toString(), it.mimetype, 0, 0, it.filename) }
        .toArrayList()

    private fun setupAttachmentPickerView() = binding.messageHolder.attachmentPicker.apply {
        setupAttachmentPickerColors()
        setupAttachmentPickerClickHandlers()
        if (isSecureChat) {
            setupAttachmentPickerForSecureChat()
        } else if (!BuildConfig.MMS_ENABLED) {
            binding.messageHolder.threadAddAttachment.beGone()
        }
    }

    private fun setupAttachmentPickerColors() = binding.messageHolder.attachmentPicker.apply {
            val buttonColors = arrayOf(
                org.fossify.commons.R.color.md_red_500,
                org.fossify.commons.R.color.md_brown_500,
                org.fossify.commons.R.color.md_pink_500,
                org.fossify.commons.R.color.md_purple_500,
                org.fossify.commons.R.color.md_teal_500,
                org.fossify.commons.R.color.md_green_500,
                org.fossify.commons.R.color.md_indigo_500,
                org.fossify.commons.R.color.md_blue_500
            ).map { ResourcesCompat.getColor(resources, it, theme) }
            arrayOf(
                choosePhotoIcon,
                chooseVideoIcon,
                takePhotoIcon,
                recordVideoIcon,
                recordAudioIcon,
                pickFileIcon,
                pickContactIcon,
                scheduleMessageIcon
            ).forEachIndexed { index, icon ->
                val iconColor = buttonColors[index]
                icon.background.applyColorFilter(iconColor)
                icon.applyColorFilter(iconColor.getContrastColor())
            }

            val textColor = getProperTextColor()
            arrayOf(
                choosePhotoText,
                chooseVideoText,
                takePhotoText,
                recordVideoText,
                recordAudioText,
                pickFileText,
                pickContactText,
                scheduleMessageText
            ).forEach { it.setTextColor(textColor) }
    }

    private fun setupAttachmentPickerClickHandlers() = binding.messageHolder.attachmentPicker.apply {
        choosePhoto.setOnClickListener {
            onChoosePhoto()
        }
        chooseVideo.setOnClickListener {
            launchGetContentIntent(arrayOf("video/*"), PICK_VIDEO_INTENT)
        }
        takePhoto.setOnClickListener {
            launchCapturePhotoIntent()
        }
        recordVideo.setOnClickListener {
            launchCaptureVideoIntent()
        }
        recordAudio.setOnClickListener {
            launchCaptureAudioIntent()
        }
        pickFile.setOnClickListener {
            launchGetContentIntent(arrayOf("*/*"), PICK_DOCUMENT_INTENT)
        }
        pickContact.setOnClickListener {
            launchPickContactIntent()
        }
        scheduleMessage.setOnClickListener {
            if (isScheduledMessage) {
                launchScheduleSendDialog(scheduledDateTime)
            } else {
                launchScheduleSendDialog()
            }
        }
    }

    private fun onChoosePhoto() {
        val requestCode = if (isSendShoutMode()) PICK_PHOTO_SHOUT_INTENT else PICK_PHOTO_DEFAULT_INTENT
        launchGetContentIntent(arrayOf("image/*"), requestCode)
    }

    private fun setupAttachmentPickerForSecureChat() {
        setupSecurePrepareImageActivityResult()
        setupStreamlinedUIForSecureChat()
    }

    private fun setupSecurePrepareImageActivityResult() {
        shoutPrepareActivityResultLaunch = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                val data = result.data ?: return@registerForActivityResult
                val imageUri = data.getStringExtra(Constants.EXTRA_MODIFIED_IMAGE_URI)?.toUri()
                val estimatedNumShouts = data.getIntExtra(Constants.EXTRA_ESTIMATED_NUM_SHOUTS, 0)

                imageUri?.let {
                    prepareSecureAttachment(imageUri)
                    estimatedNumMessagesForShoutAttachment = estimatedNumShouts
                }
            }
        }
    }

    private fun setupStreamlinedUIForSecureChat() = binding.messageHolder.threadAddAttachment.apply {
        setImageResource(R.drawable.ic_image_vector)
        setOnClickListener {
            onChoosePhoto()
        }
        // Other types of file may be sendable in future versions, but for now it's strictly images
    }

    private fun showAttachmentPicker() {
        binding.messageHolder.attachmentPickerDivider.showWithAnimation()
        binding.messageHolder.attachmentPickerHolder.showWithAnimation()
        animateAttachmentButton(rotation = -135f)
    }

    private fun maybeSetupRecycleBinView() {
        if (isRecycleBin) {
            binding.messageHolder.root.beGone()
        }
    }

    private fun hideAttachmentPicker() {
        binding.messageHolder.attachmentPickerDivider.beGone()
        binding.messageHolder.attachmentPickerHolder.apply {
            beGone()
            updateLayoutParams<ConstraintLayout.LayoutParams> {
                height = config.keyboardHeight
            }
        }
        animateAttachmentButton(rotation = 0f)
    }

    private fun animateAttachmentButton(rotation: Float) {
        binding.messageHolder.threadAddAttachment.animate()
            .rotation(rotation)
            .setDuration(500L)
            .setInterpolator(OvershootInterpolator())
            .start()
    }

    private fun setupKeyboardListener() {
        window.decorView.setOnApplyWindowInsetsListener { view, insets ->
            showOrHideAttachmentPicker()
            view.onApplyWindowInsets(insets)
        }

        val callback =
            object : WindowInsetsAnimationCompat.Callback(DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                override fun onPrepare(animation: WindowInsetsAnimationCompat) {
                    super.onPrepare(animation)
                    showOrHideAttachmentPicker()
                }

                override fun onProgress(
                    insets: WindowInsetsCompat,
                    runningAnimations: MutableList<WindowInsetsAnimationCompat>,
                ) = insets
            }
        ViewCompat.setWindowInsetsAnimationCallback(window.decorView, callback)
    }

    private fun showOrHideAttachmentPicker() {
        val type = WindowInsetsCompat.Type.ime()
        val insets = ViewCompat.getRootWindowInsets(window.decorView) ?: return
        val isKeyboardVisible = insets.isVisible(type)

        if (isKeyboardVisible) {
            val keyboardHeight = insets.getInsets(type).bottom
            val bottomBarHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom

            // check keyboard height just to be sure, 150 seems like a good middle ground between ime and navigation bar
            config.keyboardHeight = if (keyboardHeight > 150) {
                keyboardHeight - bottomBarHeight
            } else {
                getDefaultKeyboardHeight()
            }
            hideAttachmentPicker()
        }

        if (isAttachmentPickerVisible) {
            showAttachmentPicker()
        }
        else {
            hideAttachmentPicker()
        }
    }

    private fun getBottomBarColor() = if (isDynamicTheme()) {
        resources.getColor(org.fossify.commons.R.color.you_bottom_bar_color)
    } else {
        getBottomNavigationBackgroundColor()
    }

    private fun isChatMessageAShout(message: Message): Boolean {
        for (shout in viewModel.shouts.value) {
            if (shout.id == message.id) {
                return true
            }
        }
        return false
    }

    private fun prepareImageForShoutSegments(newUri: Uri, name: String) {
        val recipientName = name.takeIf { it.isNotBlank() } ?: mainPartnerName.takeIf { it.isNotBlank() } ?: threadTitle
        Intent(this, PrepareImageActivity::class.java).apply {
            putExtra(EXTRA_ORIGINAL_IMAGE_URI, newUri.toString())
            putExtra(THREAD_TITLE, recipientName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.also {
            shoutPrepareActivityResultLaunch?.launch(it)
        }
    }

    private fun prepareSecureAttachment(newUri: Uri) {
        try {
            addAttachment(newUri)
        }
        catch(e: Exception) {
            throw e
        }
    }

    private fun isSendShoutMode(): Boolean {
        return isSecureChat
    }

    private fun handleInvalidationOfSession() {
        finish()
    }

    private fun temporaryFixForEdges(binding: ViewBinding) {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val barsAndKeyboard = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )

            view.setPadding(
                barsAndKeyboard.left,
                barsAndKeyboard.top,
                barsAndKeyboard.right,
                barsAndKeyboard.bottom
            )
            insets
        }
    }

    // region SEGUE TO SECURE CHAT

    private fun launchSecureChat() {
        val safePhoneNumber = getSafePhoneNumberFromIntent() ?: throw Exception("Could not get phone number for starting a secure chat")

        lifecycleScope.launch {
            val (preexistingSession, newSessionId) = withContext(Dispatchers.IO) {
                val session = sessionsDb.getSessionWithPhoneNumber(safePhoneNumber)
                if (session == null) {
                    val sessionId = sessionUtils.establishWithContact(true, safePhoneNumber, mainPartnerName) ?: throw Error("Could not create new session ID for invitation")
                    Pair(null, sessionId)
                } else {
                    Pair(session, null)
                }
            }

            if (preexistingSession != null) {
                returnToPreexistingSession(preexistingSession)
            } else if (newSessionId != null) {
                val title = viewModel.name
                launchNewShoutSessionActivity(newSessionId, safePhoneNumber, title)
            }
        }
    }

   private fun launchNewShoutSessionActivity(sessionId: SessionId, phoneNumber: String, name: String? = null) {
        require(phoneNumber != null) { "Could not find phone number when launching Shout activity "}
        val partnerName = name ?: getPrimaryChatPartnerName()

        val newIntent = Intent(this, NewHandshakeActivity::class.java).apply {
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(THREAD_NUMBER, phoneNumber)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(THREAD_TITLE, partnerName)
            putExtra(EXTRA_CHAT_PARTNER_NAME, partnerName)
        }
        startActivity(newIntent)
    }

    private fun returnToPreexistingSession(oldSession: Session) {
        if (!oldSession.isVerified) {
            val contactName = getPrimaryChatPartnerName() ?: oldSession.senderName.takeIf { it.isNotBlank() && it != "null" }
            val sessionId = oldSession.id
                ?: throw IllegalStateException("Could not find session ID for existing handshake")
            launchNewShoutSessionActivity(sessionId, oldSession.phoneNumber, contactName)
        } else {
            Intent(this, ThreadActivity::class.java).apply {
                putExtra(THREAD_ID, threadId)
                putExtra(THREAD_TITLE, getThreadTitleFromExtra())
                putExtra(THREAD_NUMBER, oldSession.phoneNumber)
                putExtra(EXTRA_PHONE_NUMBER, oldSession.phoneNumber)
                putExtra(EXTRA_CHAT_PARTNER_NAME, mainPartnerName)
                putExtra(EXTRA_IS_SECURE, true)
                startActivity(this)
            }
        }
    }

//    private fun askToReplaceSession(session: ShoutSession, name: String) {
//        val dialog = RestartSessionWarningFragment()
//        dialog.name = name
//        dialog.sessionId = session.id ?: throw Error("Could not get session ID")
//        dialog.buttonAction = ::proceedWithRestart
//        dialog.show(supportFragmentManager, "INVALIDATE")
//    }

    // endregion

    private fun setupAppearanceForSecureMode(isSecure: Boolean) {
        val backgroundColor = if (isSecure) {
            resources.getColor(R.color.ok_thanks_secondary, applicationContext.theme)
        } else {
            getProperBackgroundColor()
        }

        binding.threadCoordinator.setBackgroundColor(backgroundColor)
        binding.threadToolbar.setBackgroundColor(backgroundColor)
        binding.threadDivider.beVisibleIf(!isSecure)

        if (isSecure) {
            binding.threadToolbar.setTitleTextColor(Color.BLACK)

            binding.threadToolbar.navigationIcon?.let { icon ->
                val wrappedIcon = DrawableCompat.wrap(icon).mutate()
                DrawableCompat.setTint(wrappedIcon, Color.BLACK)
                binding.threadToolbar.navigationIcon = wrappedIcon
            }

            binding.threadToolbar.overflowIcon?.let { icon ->
                val wrappedIcon = DrawableCompat.wrap(icon).mutate()
                DrawableCompat.setTint(wrappedIcon, Color.BLACK)
                binding.threadToolbar.overflowIcon = wrappedIcon
            }

            binding.messageHolder.threadSendButton.apply {
                icon = resources.getDrawable(R.drawable.shout_padlock_send, applicationContext.theme)
                backgroundTintList = ColorStateList.valueOf(resources.getColor(R.color.ok_thanks_primary, applicationContext.theme))
            }
        } else {
            binding.threadToolbar.setTitleTextColor(getProperTextColor())
            binding.messageHolder.threadSendButton.apply {
                icon = resources.getDrawable(R.drawable.ic_send_vector, applicationContext.theme)
                iconTint = ColorStateList.valueOf(Color.rgb(255, 255, 255))
            }
        }
    }

    private fun openSecureAttachment(encryptedAttachmentId: Long) {
        Intent(this, SecureImageActivity::class.java).apply {
            putExtra(EXTRA_SHOUT_ATTACHMENT_ID, encryptedAttachmentId)
            putExtra(EXTRA_CHAT_PARTNER_NAME, mainPartnerName)
        }.also {
            startActivity(it)
        }
    }
}
