package tools.shout.mobile.invite

import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.PERMISSION_READ_CONTACTS
import org.fossify.commons.helpers.SimpleContactsHelper
import org.fossify.commons.models.SimpleContact
import org.fossify.messages.activities.SimpleActivity
import org.fossify.messages.databinding.ActivityInviteBinding
import tools.shout.mobile.Constants

// TODO: Add "share link" to the top.
// TODO: Add share flow from options menu
// TODO: Add share flow from "they don't have Shout" button
// TODO: Copy and paste link
// TODO: Universal sharing box.

class InviteActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityInviteBinding::inflate)
    private var allContacts = ArrayList<SimpleContact>()

    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupToolbar(binding.inviteToolbar, NavigationIcon.Arrow)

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
            InviteAdapter(this, contacts, binding.contactsList, ::shareLink) { contact ->
                showInviteDialog(contact)
            }.apply {
                binding.contactsList.adapter = this
            }
        } else {
            (currAdapter as InviteAdapter).updateContacts(contacts)
        }
    }

    private fun shareLink() {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Join me on Shout Messages! ${Constants.WEBSITE_URL}")
        }
        startActivity(Intent.createChooser(shareIntent, "Share Shout via"))
    }

    private fun showInviteDialog(contact: SimpleContact) {
        val bottomSheet = BottomSheetInvite()
        bottomSheet.inviteHandler = {
            val phoneNumber = contact.phoneNumbers.firstOrNull()?.normalizedNumber
            if (phoneNumber != null) {
                sendInviteSms(phoneNumber)
            }
        }
        bottomSheet.show(supportFragmentManager, "InviteBottomSheet")
    }

    private fun sendInviteSms(phoneNumber: String) {
        val inviteIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = "smsto:$phoneNumber".toUri()
            putExtra("sms_body", "Let's chat securely on Shout Messages. Download it here: ${Constants.WEBSITE_URL}")
        }
        startActivity(inviteIntent)
    }
}
