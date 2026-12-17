package org.fossify.messages.activities

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.net.Uri
import android.os.Bundle
import android.provider.Telephony.Threads
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.widget.SearchView
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import com.google.gson.Gson
import com.reddit.indicatorfastscroll.FastScrollItemIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.applyColorFilter
import org.fossify.commons.extensions.areSystemAnimationsEnabled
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
import org.fossify.messages.extensions.conversationsDB
import org.fossify.messages.extensions.coroutineScope
import org.fossify.messages.extensions.sessionsDb
import org.fossify.messages.extensions.sessionUtils
import org.fossify.messages.helpers.SmsIntentParser
import org.fossify.messages.helpers.EXTRA_FROM_NEW_CONVERSATION_ACTIVITY
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URI
import org.fossify.messages.helpers.THREAD_ATTACHMENT_URIS
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TITLE
import org.fossify.messages.messaging.isShortCodeWithLetters
import tools.shout.mobile.Constants.EXTRA_SESSION_ID
import tools.shout.mobile.debugging.LoggingUtils
import tools.shout.mobile.dialogs.BottomSheetChooseChat

import tools.shout.mobile.models.Session
import tools.shout.mobile.models.SessionId
import tools.shout.mobile.utils.phone.StandardizedPhoneNumberUtils
import org.greenrobot.eventbus.EventBus
import tools.shout.mobile.Constants.EXTRA_IS_SECURE
import tools.shout.mobile.Constants.EXTRA_CHAT_PARTNER_NAME
import java.net.URLDecoder
import java.util.Locale


class NewConversationActivity : SimpleActivity() {
    private var allContacts = ArrayList<SimpleContact>()
    private var privateContacts = ArrayList<SimpleContact>()

    private lateinit var phoneNumberUtils: StandardizedPhoneNumberUtils
    private lateinit var loggingUtils: LoggingUtils

    private val binding by viewBinding(ActivityNewConversationBinding::inflate)

    private var currentSearchQuery = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        phoneNumberUtils = StandardizedPhoneNumberUtils(applicationContext)
        loggingUtils = LoggingUtils(applicationContext)

        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        temporaryFixForEdges(binding)
        setupDynamicTitle()
        setupOptionsMenu()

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
    }

    override fun onResume() {
        super.onResume()
        setupToolbar(binding.newConversationToolbar, NavigationIcon.Arrow)
        binding.noContactsPlaceholder2.setTextColor(getProperPrimaryColor())
        binding.noContactsPlaceholder2.underlineText()
        setupDynamicTitle()
        
        if (hasPermission(PERMISSION_READ_CONTACTS)) {
            fetchContacts()
        }
    }


    private fun initContacts() {
        if (isThirdPartyIntent()) {
            return
        }

        fetchContacts()
        binding.newConversationAddress.onTextChangeListener { searchString ->
            filterContacts(searchString)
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
            showChooseChatDialog(number, number)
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

    private fun setupOptionsMenu() {
        binding.newConversationToolbar.inflateMenu(R.menu.menu_new_conversation_options)
        val searchItem = binding.newConversationToolbar.menu.findItem(R.id.search)

        searchItem?.icon?.let { icon ->
            val wrapped = DrawableCompat.wrap(icon)
            DrawableCompat.setTint(wrapped, getProperTextColor())
            searchItem.icon = wrapped
        }

        val searchView = searchItem?.actionView as? SearchView
        searchView?.apply {
            queryHint = getString(org.fossify.commons.R.string.search)
            setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String?): Boolean {
                    hideKeyboard()
                    return true
                }

                override fun onQueryTextChange(newText: String?): Boolean {
                    filterContacts(newText.orEmpty())
                    return true
                }
            })
        }

        searchItem?.setOnActionExpandListener(object : MenuItem.OnActionExpandListener {
            override fun onMenuItemActionExpand(item: MenuItem): Boolean {
                binding.newConversationAddress.setText("")
                return true
            }

            override fun onMenuItemActionCollapse(item: MenuItem): Boolean {
                filterContacts(binding.newConversationAddress.value)
                return true
            }
        })
    }

    private fun isThirdPartyIntent(): Boolean {
        val result = SmsIntentParser.parse(intent)
        if (result != null) {
            val (body, recipients) = result
            launchStandardChat(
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
                    filterContacts(currentSearchQuery)
                }
            }
        }
    }

    private fun setupAdapter(contacts: ArrayList<SimpleContact>) {
        binding.contactsList.beVisible()
        val hasContacts = contacts.isNotEmpty()
        val layoutParams = binding.contactsList.layoutParams as android.widget.RelativeLayout.LayoutParams
        layoutParams.height = if (hasContacts) {
            android.widget.RelativeLayout.LayoutParams.MATCH_PARENT
        } else {
            android.widget.RelativeLayout.LayoutParams.WRAP_CONTENT
        }
        binding.contactsList.layoutParams = layoutParams

        val noPermission = !hasPermission(PERMISSION_READ_CONTACTS)
        val isNewConversationAddressVisible = binding.newConversationAddress.visibility == View.VISIBLE

        binding.noContactsPlaceholder.beVisibleIf(
            contacts.isEmpty() && (!isNewConversationAddressVisible || currentSearchQuery.isNotEmpty())
        )
        binding.noContactsPlaceholder2.beVisibleIf(contacts.isEmpty() && noPermission && !isNewConversationAddressVisible)

        if (contacts.isEmpty()) {
            val placeholderText = if (!noPermission) {
                org.fossify.commons.R.string.no_contacts_found
            } else {
                org.fossify.commons.R.string.no_access_to_contacts
            }

            binding.noContactsPlaceholder.text = getString(placeholderText)
        }

        val currAdapter = binding.contactsList.adapter
        if (currAdapter == null) {
            ContactsAdapter(this, contacts, binding.contactsList, true) {
                if (it is String && it == "new_contact") {
                    val intent = Intent(this, SaveNewContactActivity::class.java)
                    startActivity(intent)
                } else {
                    hideKeyboard()
                    val contact = it as SimpleContact
                    val phoneNumbers = contact.phoneNumbers
                    if (phoneNumbers.size > 1) {
                        val primaryNumber = contact.phoneNumbers.find { it.isPrimary }
                        if (primaryNumber != null) {
                            showChooseChatDialog(primaryNumber.value, contact.name)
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
                                showChooseChatDialog(it as String, contact.name)
                            }
                        }
                    } else {
                        showChooseChatDialog(phoneNumbers.first().normalizedNumber, contact.name)
                    }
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
            runOnUiThread {
                callback()
            }
        }
    }

    private fun setupLetterFastscroller(contacts: ArrayList<SimpleContact>) {
        binding.contactsLetterFastscroller.setupWithRecyclerView(binding.contactsList, { position ->
            try {
                val contactPosition = position - 1
                if (contactPosition < 0) {
                    return@setupWithRecyclerView FastScrollItemIndicator.Text("")
                }
                val name = contacts[contactPosition].name
                val character = if (name.isNotEmpty()) name.substring(0, 1) else ""
                FastScrollItemIndicator.Text(
                    character.uppercase(Locale.getDefault()).normalizeString()
                )
            } catch (e: Exception) {
                FastScrollItemIndicator.Text("")
            }
        })
    }

    private fun launchStandardChat(phoneNumber: String, name: String, body: String = "") {
        hideKeyboard()

        coroutineScope.launch(Dispatchers.IO) {
            val numbers = phoneNumber.split(";").toSet()
            val number = if (numbers.size == 1) phoneNumber else Gson().toJson(numbers)
            unclearConversation(number)

            withContext(Dispatchers.Main) {
                launchChatActivity(number, name, null)
            }
        }
    }

    private fun launchChatActivity(phoneNumber: String, name: String, session: Session?) {
        val threadId = Threads.getOrCreateThreadId(applicationContext, phoneNumber)
        val currentIntent = intent

        coroutineScope.launch(Dispatchers.IO) {
            conversationsDB.getConversationWithThreadId(threadId)?.also {
                if (it.isCleared) {
                    it.isCleared = false
                    conversationsDB.insertOrUpdate(it)
                }
            }

            withContext(Dispatchers.Main) {
                val chatIntent = Intent(this@NewConversationActivity, ThreadActivity::class.java).apply {
                    putExtra(THREAD_ID, threadId)
                    putExtra(EXTRA_FROM_NEW_CONVERSATION_ACTIVITY, true)
                    putExtra(THREAD_TITLE, name)
                    putExtra(THREAD_NUMBER, phoneNumber)
                    putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
                    putExtra(EXTRA_CHAT_PARTNER_NAME, name)
                    session?.let { putExtra(EXTRA_SESSION_ID, it.id) }
                    putExtra(EXTRA_IS_SECURE, session != null)

                    if (currentIntent.action == Intent.ACTION_SEND && currentIntent.extras?.containsKey(Intent.EXTRA_STREAM) == true) {
                        val uri = currentIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                        putExtra(THREAD_ATTACHMENT_URI, uri?.toString())
                    } else if (currentIntent.action == Intent.ACTION_SEND_MULTIPLE && currentIntent.extras?.containsKey(
                            Intent.EXTRA_STREAM
                        ) == true
                    ) {
                        val uris = currentIntent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                        putExtra(THREAD_ATTACHMENT_URIS, uris)
                    }
                }

                startActivity(chatIntent)
                finish()
            }
        }
    }

    private fun showChooseChatDialog(phoneNumber: String, name: String) {
        if (phoneNumber.isEmpty()) {
            toast(R.string.empty_destination_address)
            binding.newConversationAddress.requestFocus()
            return
        }

        BottomSheetChooseChat().apply {
            onSecureChat = {
                launchSecureChat(phoneNumber, name)
            }
            onStandardChat = {
                launchStandardChat(phoneNumber, name)
            }
            show(supportFragmentManager, "BottomSheetChooseChat")
        }
    }

    private fun launchSecureChat(phoneNumber: String, name: String) {
        val safePhoneNumber = phoneNumberUtils.standardizeIntoE164(phoneNumber)

        lifecycleScope.launch {
            val (preexistingSession, newSessionId) = withContext(Dispatchers.IO) {
                unclearConversation(phoneNumber)
                val session = sessionsDb.getSessionWithPhoneNumber(safePhoneNumber)
                if (session == null) {
                    val sessionId = sessionUtils.establishWithContact(true, safePhoneNumber, name)
                    Pair(null, sessionId)
                } else {
                    Pair(session, null)
                }
            }

            if (preexistingSession != null) {
                returnToPreexistingSession(preexistingSession)
            } else if (newSessionId != null) {
                launchNewShoutSessionActivity(newSessionId, safePhoneNumber, name)
            } else {
                toast("Could not establish secure session")
            }
        }
    }

    private fun launchNewShoutSessionActivity(
        sessionId: SessionId,
        phoneNumber: String,
        name: String? = null
    ) {
        val newIntent = Intent(this, NewHandshakeActivity::class.java).apply {
            putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
            putExtra(THREAD_NUMBER, phoneNumber)
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(THREAD_TITLE, name)
            putExtra(EXTRA_CHAT_PARTNER_NAME, name)

        }
        startActivity(newIntent)
        finish()
    }

    private fun returnToPreexistingSession(oldSession: Session) {
        if (!oldSession.isVerified) {
            val contactName = oldSession.senderName.takeIf { it.isNotBlank() && it != "null" }
            launchNewShoutSessionActivity(oldSession.id!!, oldSession.phoneNumber, contactName)
        } else {
            launchChatActivity(oldSession.phoneNumber, "", oldSession)
        }
    }

    private fun unclearConversation(phoneNumber: String) {
        conversationsDB.getConversationWithPhoneNumber(phoneNumber)?.also {
            it.isCleared = false
            conversationsDB.insertOrUpdate(it)
        }

    }

    private fun setupDynamicTitle() {
        val newTitle = getString(R.string.new_conversation)
        title = newTitle
        binding.newConversationToolbar.title = newTitle
    }


    private fun proceedWithRestart(sessionId: SessionId) {
        lifecycleScope.launch(Dispatchers.IO) {
            val oldSession = sessionsDb.getSession(sessionId)
            if (oldSession != null) {
                val safePhoneNumber = phoneNumberUtils.standardizeIntoE164(oldSession.phoneNumber)
                val contactName = oldSession.senderName.takeIf { it.isNotBlank() && it != "null" }
                val newSessionId = sessionUtils.establishWithContact(true, safePhoneNumber, contactName)
                withContext(Dispatchers.Main) {
                    if (newSessionId != null) {
                        launchNewShoutSessionActivity(newSessionId, safePhoneNumber, contactName)
                    } else {
                        toast("Could not restart secure session")
                    }
                }
            } else {
                deletePreexistingSession(sessionId)
            }
        }
    }

    private suspend fun deletePreexistingSession(sessionId: SessionId) {
        sessionsDb.deleteSession(sessionId)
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

    // TODO: DRY
    private fun filterContacts(searchString: String) {
        currentSearchQuery = searchString

        if (searchString.isEmpty()) {
            setupAdapter(allContacts)
            return
        }

        val normalizedQuery = searchString.normalizeString()
        val filteredContacts = ArrayList<SimpleContact>()

        allContacts.forEach { contact ->
            if (contact.phoneNumbers.any { it.normalizedNumber.contains(searchString, true) } ||
                contact.name.contains(searchString, true) ||
                contact.name.contains(normalizedQuery, true) ||
                contact.name.normalizeString().contains(searchString, true)
            ) {
                filteredContacts.add(contact)
            }
        }

        filteredContacts.sortWith(compareBy { !it.name.startsWith(searchString, true) })
        setupAdapter(filteredContacts)
    }

}
