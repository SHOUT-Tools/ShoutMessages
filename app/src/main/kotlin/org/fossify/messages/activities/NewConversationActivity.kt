package org.fossify.messages.activities

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.net.Uri
import android.os.Bundle
import android.provider.Telephony.Threads
import android.view.WindowManager
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import com.google.gson.Gson
import com.reddit.indicatorfastscroll.FastScrollItemIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.areSystemAnimationsEnabled
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.beVisible
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getColorStateList
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.getMyContactsCursor
import org.fossify.commons.extensions.getPhoneNumberTypeText
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.hasPermission
import org.fossify.commons.extensions.hideKeyboard
import org.fossify.commons.extensions.normalizeString
import org.fossify.commons.extensions.onTextChangeListener
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.underlineText
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.value
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.MyContactsContentProvider
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.commons.models.RadioItem
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.R
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.adapters.ContactsAdapter
import org.fossify.messages.databinding.ActivityNewConversationBinding
import org.fossify.messages.databinding.ItemSuggestedContactBinding
import org.fossify.messages.extensions.getSuggestedContacts
import org.fossify.messages.extensions.getThreadId
import org.fossify.messages.extensions.shoutSessionUtils
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.helpers.SmsIntentParser
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.messaging.isShortCodeWithLetters
import tools.shout.mobile.Constants.EXTRA_IS_SHOUT
import tools.shout.mobile.Constants.EXTRA_SESSION_ID
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.dialogs.RestartSessionWarningFragment
import tools.shout.mobile.handshake.HandshakeEvent
import tools.shout.mobile.models.ShoutSession
import tools.shout.mobile.models.ShoutSessionId
import tools.shout.mobile.utils.phone.StandardizedPhoneNumberUtils
import org.greenrobot.eventbus.EventBus
import java.net.URLDecoder
import java.util.Locale


class NewConversationActivity : SimpleActivity() {
    private var allContacts = ArrayList<SimpleContact>()
    private var privateContacts = ArrayList<SimpleContact>()
    private var isInShoutMode: Boolean = true

    private lateinit var phoneNumberUtils: StandardizedPhoneNumberUtils
    private lateinit var loggingUtils: LoggingUtils

    private val binding by viewBinding(ActivityNewConversationBinding::inflate)

    override fun onCreate(savedInstanceState: Bundle?) {
        phoneNumberUtils = StandardizedPhoneNumberUtils(applicationContext)
        loggingUtils = LoggingUtils(applicationContext)

        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        temporaryFixForEdges(binding)
        setupDynamicTitle()

        updateTextColors(binding.newConversationHolder)

        updateMaterialActivityViews(
            mainCoordinatorLayout = binding.newConversationCoordinator,
            nestedView = binding.contactsList,
            useTransparentNavigation = true,
            useTopSearchMenu = false
        )
        setupMaterialScrollListener(
            scrollingView = binding.contactsList,
            toolbar = binding.newConversationToolbar
        )

        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        binding.newConversationAddress.requestFocus()

        // READ_CONTACTS permission is not mandatory, but without it we won't be able to show any suggestions during typing
        handlePermission(PERMISSION_READ_CONTACTS) {
            initContacts()
        }

        if (isShoutEnabled()) {
            setupShoutFeatures()
        }
        else {
            hideShoutFeatures()
        }
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newConversationToolbar, NavigationIcon.Arrow)
        binding.noContactsPlaceholder2.setTextColor(getProperPrimaryColor())
        binding.noContactsPlaceholder2.underlineText()
        binding.suggestionsLabel.setTextColor(getProperPrimaryColor())
        setupDynamicTitle()
    }

    private fun isShoutEnabled(): Boolean {
        return intent.getBooleanExtra(EXTRA_IS_SHOUT, false)
    }

    private fun setupShoutFeatures() {
        isInShoutMode = true
    }

    private fun hideShoutFeatures() {
        isInShoutMode = false
    }

    private fun initContacts() {
        if (isThirdPartyIntent()) {
            return
        }

        fetchContacts()
        binding.newConversationAddress.onTextChangeListener { searchString ->
            val filteredContacts = ArrayList<SimpleContact>()
            allContacts.forEach { contact ->
                if (contact.phoneNumbers.any { it.normalizedNumber.contains(searchString, true) } ||
                    contact.name.contains(searchString, true) ||
                    contact.name.contains(searchString.normalizeString(), true) ||
                    contact.name.normalizeString().contains(searchString, true)) {
                    filteredContacts.add(contact)
                }
            }

            filteredContacts.sortWith(compareBy { !it.name.startsWith(searchString, true) })
            setupAdapter(filteredContacts)

            binding.newConversationConfirm.beVisibleIf(searchString.length > 2)
        }

        binding.newConversationConfirm.applyColorFilter(getProperTextColor())
        binding.newConversationConfirm.setOnClickListener {
            val number = binding.newConversationAddress.value
            if (isShortCodeWithLetters(number)) {
                binding.newConversationAddress.setText("")
                toast(R.string.invalid_short_code, length = Toast.LENGTH_LONG)
                return@setOnClickListener
            }
            launchNextActivity(number, number)
        }

        binding.noContactsPlaceholder2.setOnClickListener {
            handlePermission(PERMISSION_READ_CONTACTS) {
                if (it) {
                    fetchContacts()
                }
            }
        }

        val properPrimaryColor = getProperPrimaryColor()
        binding.contactsLetterFastscroller.textColor = getProperTextColor().getColorStateList()
        binding.contactsLetterFastscroller.pressedTextColor = properPrimaryColor
        binding.contactsLetterFastscrollerThumb.setupWithFastScroller(binding.contactsLetterFastscroller)
        binding.contactsLetterFastscrollerThumb.textColor = properPrimaryColor.getContrastColor()
        binding.contactsLetterFastscrollerThumb.thumbColor = properPrimaryColor.getColorStateList()
    }

    private fun isThirdPartyIntent(): Boolean {
        val result = SmsIntentParser.parse(intent)
        if (result != null) {
            val (body, recipients) = result
            launchNextActivity(
                phoneNumber = URLDecoder.decode(recipients.replace("+", "%2b").trim()),
                name = "",
                body = body
            )
            finish()
            return true
        }
        return false
    }

    private fun fetchContacts() {
        fillSuggestedContacts {
            SimpleContactsHelper(this).getAvailableContacts(false) {
                allContacts = it

                if (privateContacts.isNotEmpty()) {
                    allContacts.addAll(privateContacts)
                    allContacts.sort()
                }

                runOnUiThread {
                    setupAdapter(allContacts)
                }
            }
        }
    }

    private fun setupAdapter(contacts: ArrayList<SimpleContact>) {
        val hasContacts = contacts.isNotEmpty()
        binding.contactsList.beVisibleIf(hasContacts)
        binding.noContactsPlaceholder.beVisibleIf(!hasContacts)
        binding.noContactsPlaceholder2.beVisibleIf(
            !hasContacts && !hasPermission(
                PERMISSION_READ_CONTACTS
            )
        )

        if (!hasContacts) {
            val placeholderText = if (hasPermission(PERMISSION_READ_CONTACTS)) {
                org.fossify.commons.R.string.no_contacts_found
            } else {
                org.fossify.commons.R.string.no_access_to_contacts
            }

            binding.noContactsPlaceholder.text = getString(placeholderText)
        }

        val currAdapter = binding.contactsList.adapter
        if (currAdapter == null) {
            ContactsAdapter(this, contacts, binding.contactsList) {
                hideKeyboard()
                val contact = it as SimpleContact
                val phoneNumbers = contact.phoneNumbers
                if (phoneNumbers.size > 1) {
                    val primaryNumber = contact.phoneNumbers.find { it.isPrimary }
                    if (primaryNumber != null) {
                        launchNextActivity(primaryNumber.value, contact.name)
                    } else {
                        val items = ArrayList<RadioItem>()
                        phoneNumbers.forEachIndexed { index, phoneNumber ->
                            val type = getPhoneNumberTypeText(phoneNumber.type, phoneNumber.label)
                            items.add(
                                RadioItem(
                                    index,
                                    "${phoneNumber.normalizedNumber} ($type)",
                                    phoneNumber.normalizedNumber
                                )
                            )
                        }

                        RadioGroupDialog(this, items) {
                            launchNextActivity(it as String, contact.name)
                        }
                    }
                } else {
                    launchNextActivity(phoneNumbers.first().normalizedNumber, contact.name)
                }
            }.apply {
                binding.contactsList.adapter = this
            }

            if (areSystemAnimationsEnabled) {
                binding.contactsList.scheduleLayoutAnimation()
            }
        } else {
            (currAdapter as ContactsAdapter).updateContacts(contacts)
        }

        setupLetterFastscroller(contacts)
    }

    private fun fillSuggestedContacts(callback: () -> Unit) {
        val privateCursor = getMyContactsCursor(false, true)
        ensureBackgroundThread {
            privateContacts = MyContactsContentProvider.getSimpleContacts(this, privateCursor)
            val suggestions = getSuggestedContacts(privateContacts)
            runOnUiThread {
                binding.suggestionsHolder.removeAllViews()
                if (suggestions.isEmpty()) {
                    binding.suggestionsLabel.beGone()
                    binding.suggestionsScrollview.beGone()
                } else {
                    binding.suggestionsLabel.beVisible()
                    binding.suggestionsScrollview.beVisible()
                    suggestions.forEach {
                        val contact = it
                        ItemSuggestedContactBinding.inflate(layoutInflater).apply {
                            suggestedContactName.text = contact.name
                            suggestedContactName.setTextColor(getProperTextColor())

                            if (!isDestroyed) {
                                SimpleContactsHelper(this@NewConversationActivity).loadContactImage(
                                    contact.photoUri,
                                    suggestedContactImage,
                                    contact.name
                                )
                                binding.suggestionsHolder.addView(root)
                                root.setOnClickListener {
                                    launchNextActivity(
                                        contact.phoneNumbers.first().normalizedNumber,
                                        contact.name
                                    )
                                }
                            }
                        }
                    }
                }
                callback()
            }
        }
    }

    private fun setupLetterFastscroller(contacts: ArrayList<SimpleContact>) {
        binding.contactsLetterFastscroller.setupWithRecyclerView(binding.contactsList, { position ->
            try {
                val name = contacts[position].name
                val character = if (name.isNotEmpty()) name.substring(0, 1) else ""
                FastScrollItemIndicator.Text(
                    character.uppercase(Locale.getDefault()).normalizeString()
                )
            } catch (e: Exception) {
                FastScrollItemIndicator.Text("")
            }
        })
    }

    private fun launchNextActivity(phoneNumber: String, name: String, body: String = "") {
        hideKeyboard()

        if (isInShoutMode) {
            lifecycleScope.launch(Dispatchers.IO) {
                val standardizedPhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber)
                val preexistingSession = sessionsDb.getShoutSessionWithPhoneNumber(standardizedPhoneNumber)

                if (preexistingSession != null) {
                    returnToPreexistingSession(preexistingSession, name)
                }
                else {
                    val newSessionId = shoutSessionUtils.establishWithContact(true,  standardizedPhoneNumber) ?: throw Error("Could not create new session ID for invitation")
                    launchNewShoutSessionActivity(newSessionId, phoneNumber, name)
                }
            }
        }
        else {
            val numbers = phoneNumber.split(";").toSet()
            val number = if (numbers.size == 1) phoneNumber else Gson().toJson(numbers)

            val threadId = getThreadId(numbers)

            launchChatActivity(number, name, null)

        }
    }

    // Sets up a wizard for Shout public key exchange.
    private fun launchNewShoutSessionActivity(sessionId: ShoutSessionId, phoneNumber: String, name: String?) {
        val newIntent = Intent(this, NewHandshakeActivity::class.java).apply {
            putExtra(THREAD_TITLE, name)
            putExtra(EXTRA_IS_SHOUT, true)
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(EXTRA_SESSION_ID, sessionId)
        }
        finish()
        startActivity(newIntent)
    }

    private fun launchChatActivity(phoneNumber: String, name: String, session: ShoutSession?) {
        val threadId = Threads.getOrCreateThreadId(applicationContext, phoneNumber)

        val chatIntent = Intent(this, ThreadActivity::class.java).apply {
            putExtra(THREAD_ID, threadId)
            putExtra(THREAD_TITLE, name)
//            putExtra(THREAD_TEXT, body.ifEmpty { intent.getStringExtra(Intent.EXTRA_TEXT) })
            putExtra(THREAD_NUMBER, phoneNumber)
            session?.let { putExtra(EXTRA_SESSION_ID, it.id) }
            putExtra(EXTRA_IS_SHOUT, false)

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
        }

        startActivity(chatIntent)
        finish()

    }

    private fun setupDynamicTitle() {
            val newTitle = if (isShoutEnabled()) {
                "New Private Conversation"
            }
            else {
                getString(R.string.new_conversation)
            }

            title = newTitle
            binding.newConversationToolbar.title = newTitle
    }

    private fun returnToPreexistingSession(oldSession: ShoutSession, name: String) {
            if (!oldSession.isVerified) {
                launchNewShoutSessionActivity(oldSession.id!!, oldSession.phoneNumber, name)
            }
            else {
                launchChatActivity(oldSession.phoneNumber, name, oldSession)
            }
    }

    private fun askToReplaceSession(session: ShoutSession, name: String) {
        val dialog = RestartSessionWarningFragment()
        dialog.name = name
        dialog.sessionId = session.id ?: throw Error("Could not get session ID")
        dialog.buttonAction = ::proceedWithRestart
        dialog.show(supportFragmentManager, "INVALIDATE")
    }

    private fun proceedWithRestart(sessionId: ShoutSessionId) {
        lifecycleScope.launch(Dispatchers.IO) {
            deletePreexistingSession(sessionId)
            postResetEvent(sessionId)
        }
    }

    private suspend fun deletePreexistingSession(sessionId: ShoutSessionId) {
        sessionsDb.deleteShoutSession(sessionId)
    }

    private fun postResetEvent(sessionId: ShoutSessionId) {
        val newEvent = HandshakeEvent.InvalidateSession(sessionId)
        EventBus.getDefault().post(newEvent)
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

}
