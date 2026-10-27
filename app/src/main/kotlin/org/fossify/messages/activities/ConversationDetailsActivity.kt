package org.fossify.messages.activities

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.viewModels
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.notificationManager
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.adapters.ContactsAdapter
import org.fossify.messages.adapters.ThumbnailsAdapter
import org.fossify.messages.databinding.ActivityConversationDetailsBinding
import org.fossify.messages.dialogs.RenameConversationDialog
import org.fossify.messages.extensions.*
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.models.Conversation
import tools.shout.mobile.Constants.EXTRA_IS_SECURE

class ConversationDetailsActivity : SimpleActivity() {

    private var threadId: Long = 0L
    private var isSecure: Boolean = false
    private var conversation: Conversation? = null
    private lateinit var participants: ArrayList<SimpleContact>

    private val binding by viewBinding(ActivityConversationDetailsBinding::inflate)
    private val viewModel: ConversationDetailsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        temporaryFixForEdges(binding)

        updateMaterialActivityViews(
            mainCoordinatorLayout = binding.conversationDetailsCoordinator,
            nestedView = binding.participantsRecyclerview,
            useTransparentNavigation = true,
            useTopSearchMenu = false
        )
        setupMaterialScrollListener(
            scrollingView = binding.conversationDetailsNestedScrollview,
            toolbar = binding.conversationDetailsToolbar
        )

        threadId = intent.getLongExtra(THREAD_ID, 0L)
        isSecure = intent.getBooleanExtra(EXTRA_IS_SECURE, false)

        if (isSecure) {
            viewModel.setup(this, threadId, isSecure)
        }

        ensureBackgroundThread {
            conversation = conversationsDB.getConversationWithThreadId(threadId)
            participants = if (conversation != null && conversation!!.isScheduled) {
                val message = messagesDb.getThreadMessages(conversation!!.threadId).firstOrNull()
                message?.participants ?: arrayListOf()
            } else {
                getThreadParticipants(threadId, null)
            }

            runOnUiThread {
                setupSecureOrStandardUI(isSecure)
                setupTextViews()
                setupParticipants()
                setupCustomNotifications()
            }
        }

        lifecycleScope.launch {
            viewModel.showThumbnails.collect { shouldShow ->
                binding.switchThumbnails.isChecked = shouldShow
                updateThumbnailsAdapter()
                updateThumbnailSettingInDB(shouldShow)
            }
        }

        binding.switchThumbnails.setOnCheckedChangeListener { _, isChecked ->
            viewModel.setShowThumbnails(this, isChecked)
        }

        lifecycleScope.launch {
            viewModel.attachmentSizes.collect {
                updateThumbnailsAdapter()
            }
        }

        lifecycleScope.launch {
            viewModel.shoutsWithAttachments.collect {
                updateThumbnailsAdapter()
            }
        }
    }

    private fun updateThumbnailsAdapter() {
        val items = viewModel.shoutsWithAttachments.value
        val showThumbnails = viewModel.showThumbnails.value
        val sizes = viewModel.attachmentSizes.value

        if (items.isNotEmpty()) {
            val thumbnailsAdapter = ThumbnailsAdapter(items, showThumbnails, sizes) { id ->
                try {
                    runBlocking(Dispatchers.IO) {
                        shoutAttachmentsDb.getAttachmentWithId(id)?.bytes
                    }
                } catch (_: Exception) {
                    null
                }
            }
            binding.thumbnailsRecyclerview.adapter = thumbnailsAdapter
            binding.mediaHeading.beVisible()
            binding.mediaSwitchHolder.beVisible()
            binding.thumbnailsRecyclerview.beVisible()
        } else {
            binding.mediaHeading.beGone()
            binding.mediaSwitchHolder.beGone()
            binding.thumbnailsRecyclerview.beGone()
        }
    }

    private fun updateThumbnailSettingInDB(isShowingThumbnails: Boolean) {
        viewModel.updateThumbnailSettingForConversation(isShowingThumbnails)
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.conversationDetailsToolbar, NavigationIcon.Arrow)
    }

    private fun setupCustomNotifications() {
        binding.apply {
            notificationsHeading.beVisible()
            customNotificationsHolder.beVisible()
            customNotifications.isChecked = config.customNotifications.contains(threadId.toString())
            customNotificationsButton.beVisibleIf(customNotifications.isChecked)

            customNotificationsHolder.setOnClickListener {
                customNotifications.toggle()
                if (customNotifications.isChecked) {
                    customNotificationsButton.beVisible()
                    config.addCustomNotificationsByThreadId(threadId)
                    createNotificationChannel()
                } else {
                    customNotificationsButton.beGone()
                    config.removeCustomNotificationsByThreadId(threadId)
                    removeNotificationChannel()
                }
            }

            customNotificationsButton.setOnClickListener {
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    putExtra(Settings.EXTRA_CHANNEL_ID, threadId.toString())
                    startActivity(this)
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val name = conversation?.title
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setLegacyStreamType(AudioManager.STREAM_NOTIFICATION)
            .build()

        NotificationChannel(threadId.toString(), name, NotificationManager.IMPORTANCE_HIGH).apply {
            setBypassDnd(false)
            enableLights(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                audioAttributes
            )
            enableVibration(true)
            notificationManager.createNotificationChannel(this)
        }
    }

    private fun setupSecureOrStandardUI(isSecure: Boolean) = binding.apply {
        if (isSecure) {
            membersHeading.visibility = View.GONE
            participantsRecyclerview.visibility = View.GONE

            mediaHeading.visibility = View.VISIBLE
            mediaSwitchHolder.visibility = View.VISIBLE
            thumbnailsRecyclerview.visibility = View.VISIBLE
        }
        else {
            mediaHeading.visibility = View.GONE
            mediaSwitchHolder.visibility = View.GONE
            thumbnailsRecyclerview.visibility = View.GONE
        }
    }

    private fun removeNotificationChannel() {
        notificationManager.deleteNotificationChannel(threadId.toString())
    }

    private fun setupTextViews() {
        binding.conversationName.apply {
            var title = conversation?.title
            if (isSecure) title = "\uD83D\uDC99 $title"

            text = title
            setOnClickListener {
                RenameConversationDialog(
                    this@ConversationDetailsActivity,
                    conversation!!
                ) { title ->
                    text = title
                    ensureBackgroundThread {
                        conversation = renameConversation(conversation!!, newTitle = title)
                    }
                }
            }
        }
    }

    private fun setupParticipants() {
        if (!isSecure) {
            val adapter = ContactsAdapter(this, participants, binding.participantsRecyclerview, false, {
                val contact = it as SimpleContact
                val address = contact.phoneNumbers.first().normalizedNumber
                getContactFromAddress(address) { simpleContact ->
                    if (simpleContact != null) {
                        startContactDetailsIntent(simpleContact)
                    }
                }
            })
            binding.participantsRecyclerview.adapter = adapter
        }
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
}

