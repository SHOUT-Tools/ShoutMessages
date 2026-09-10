package org.fossify.messages.activities

import android.Manifest
import android.content.ContentProviderOperation
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.messages.R

class SaveNewContactActivity : SimpleActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_save_new_contact)

        val holder = findViewById<ViewGroup>(R.id.save_new_contact_holder)
        updateTextColors(holder)

        val coordinator = findViewById<CoordinatorLayout>(R.id.save_new_contact_coordinator)
        updateMaterialActivityViews(
            mainCoordinatorLayout = coordinator,
            nestedView = null,
            useTransparentNavigation = true,
            useTopSearchMenu = false
        )

        findViewById<Button>(R.id.btn_save_contact).setOnClickListener {
            val permission = Manifest.permission.WRITE_CONTACTS
            if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
                saveContact()
            } else {
                ActivityCompat.requestPermissions(this, arrayOf(permission), 101)
            }
        }

        temporaryFixForEdges(coordinator)
    }

    override fun onResume() {
        super.onResume()
        val toolbar = findViewById<Toolbar>(R.id.save_new_contact_toolbar)
        setupToolbar(toolbar, NavigationIcon.Arrow)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            saveContact()
        } else {
            Toast.makeText(this, "Write Contacts permission is required to save contacts.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveContact() {
        val name = findViewById<EditText>(R.id.new_contact_name).text.toString().trim()
        val phone = findViewById<EditText>(R.id.new_contact_phone).text.toString().trim()

        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter a name", Toast.LENGTH_SHORT).show()
            return
        }
        if (phone.isEmpty()) {
            Toast.makeText(this, "Please enter a phone number", Toast.LENGTH_SHORT).show()
            return
        }

        val ops = ArrayList<ContentProviderOperation>()
        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
            .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
            .build())

        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
            .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
            .build())

        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
            .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
            .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
            .build())

        try {
            contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            Toast.makeText(this, "Contact saved successfully", Toast.LENGTH_SHORT).show()
            finish()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to save contact: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun temporaryFixForEdges(rootView: View) {
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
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
