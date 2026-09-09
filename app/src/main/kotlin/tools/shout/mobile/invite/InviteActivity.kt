package tools.shout.mobile.invite

import android.content.Intent
import android.content.Intent.EXTRA_PHONE_NUMBER
import android.os.Bundle
import android.provider.Telephony.Threads
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.viewbinding.ViewBinding
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.activities.ThreadActivity
import org.fossify.messages.databinding.ActivityInviteBinding
import org.fossify.messages.helpers.THREAD_ID
import org.fossify.messages.helpers.THREAD_NUMBER
import org.fossify.messages.helpers.THREAD_TEXT
import org.fossify.messages.helpers.THREAD_TITLE
import tools.shout.mobile.Constants

class InviteActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityInviteBinding::inflate)
    private var allContacts = ArrayList<SimpleContact>()

    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupToolbar(binding.inviteToolbar, NavigationIcon.Arrow)
        temporaryFixForEdges(binding)

        updateMaterialActivityViews(
            mainCoordinatorLayout = binding.inviteCoordinator,
            nestedView = binding.contactsList,
            useTransparentNavigation = true,
            useTopSearchMenu = false
        )

        handlePermission(PERMISSION_READ_CONTACTS) {
            if (it) {
                initContacts()
            } else {
                binding.noContactsPlaceholder.beVisibleIf(true)
            }
        }
    }

    private fun initContacts() {
        fetchContacts()
    }

    private fun fetchContacts() {
        SimpleContactsHelper(this).getAvailableContacts(false) {
            allContacts = it
            runOnUiThread {
                setupAdapter(allContacts)
            }
        }
    }

    private fun setupAdapter(contacts: ArrayList<SimpleContact>) {
        val hasContacts = contacts.isNotEmpty()
        binding.contactsList.beVisibleIf(hasContacts)
        binding.noContactsPlaceholder.beVisibleIf(!hasContacts)

        val currAdapter = binding.contactsList.adapter
        if (currAdapter == null) {
            InviteAdapter(this, contacts, binding.contactsList, ::showShareLink) { contact ->
                showInviteDialog(contact)
            }.apply {
                binding.contactsList.adapter = this
            }
        } else {
            (currAdapter as InviteAdapter).updateContacts(contacts)
        }
    }

    private fun showShareLink() {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Join me on Shout Messages! ${Constants.WEBSITE_URL}")
        }
        startActivity(Intent.createChooser(shareIntent, "Share Shout Messages via"))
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
