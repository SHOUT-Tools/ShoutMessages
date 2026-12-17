package org.fossify.messages.activities

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.provider.ContactsContract
import android.widget.ArrayAdapter
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.widget.Toolbar
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.PERMISSION_WRITE_CONTACTS
import org.fossify.commons.views.MyTextInputLayout
import org.fossify.messages.R
import org.fossify.messages.extensions.phoneNumberUtils

class SaveNewContactActivity : SimpleActivity() {

    private var isSaving = false

    override fun onCreate(savedInstanceState: Bundle?) {
        isMaterialActivity = true
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_save_new_contact)

        val holder = findViewById<ViewGroup>(R.id.save_new_contact_holder)
        updateTextColors(holder)
        setContactFieldColors()
        setupCountryCodeDropdown()

        val coordinator = findViewById<CoordinatorLayout>(R.id.save_new_contact_coordinator)
        updateMaterialActivityViews(
            mainCoordinatorLayout = coordinator,
            nestedView = null,
            useTransparentNavigation = true,
            useTopSearchMenu = false
        )

        findViewById<Button>(R.id.btn_save_contact).setOnClickListener {
            if (isSaving) {
                return@setOnClickListener
            }
            isSaving = true
            it.isEnabled = false
            handlePermission(PERMISSION_WRITE_CONTACTS) { granted ->
                if (granted) {
                    saveContact()
                } else {
                    setSavingEnabled(true)
                    Toast.makeText(this, "Write Contacts permission is required to save contacts.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        temporaryFixForEdges(coordinator)
    }

    override fun onResume() {
        super.onResume()
        val toolbar = findViewById<Toolbar>(R.id.save_new_contact_toolbar)
        setupToolbar(toolbar, NavigationIcon.Arrow)
        toolbar.setBackgroundColor(Color.TRANSPARENT)
        toolbar.setTitleTextColor(Color.BLACK)
        toolbar.navigationIcon?.mutate()?.setTint(Color.BLACK)
    }

    private fun setContactFieldColors() {
        val textColor = getColor(R.color.ok_thanks_black)
        val hintColor = getColor(R.color.ok_thanks_offblack)
        val hintColors = ColorStateList.valueOf(hintColor)
        val fields = listOf(
            R.id.new_contact_first_name_layout to R.id.new_contact_first_name,
            R.id.new_contact_last_name_layout to R.id.new_contact_last_name,
            R.id.new_contact_country_code_layout to R.id.new_contact_country_code,
            R.id.new_contact_phone_layout to R.id.new_contact_phone
        )

        fields.forEach { (layoutId, editTextId) ->
            findViewById<MyTextInputLayout>(layoutId).apply {
                setDefaultHintTextColor(hintColors)
            }
            findViewById<EditText>(editTextId).apply {
                setTextColor(textColor)
                setHintTextColor(hintColor)
            }
        }
    }

    private fun setupCountryCodeDropdown() {
        val phoneNumberUtil = PhoneNumberUtil.getInstance()
        val countries = phoneNumberUtil.supportedRegions
            .filter { it != "001" }
            .mapNotNull { region ->
                val callingCode = phoneNumberUtil.getCountryCodeForRegion(region)
                if (callingCode <= 0) null else region to "$region +$callingCode"
            }
            .sortedBy { it.first }
        val countryCodeField =
            findViewById<MaterialAutoCompleteTextView>(R.id.new_contact_country_code)
        countryCodeField.setAdapter(
            ArrayAdapter(
                this,
                android.R.layout.simple_dropdown_item_1line,
                countries.map { it.second }
            )
        )
        val defaultRegion = phoneNumberUtils.getDefaultRegion()
        val defaultCountry = countries.firstOrNull { it.first == defaultRegion } ?: countries.firstOrNull()
        defaultCountry?.let { countryCodeField.setText(it.second, false) }
    }

    private fun saveContact() {
        val firstName = findViewById<EditText>(R.id.new_contact_first_name).text.toString().trim()
        val lastName = findViewById<EditText>(R.id.new_contact_last_name).text.toString().trim()
        val countryCode = findViewById<EditText>(R.id.new_contact_country_code).text.toString().trim()
        val phoneNumber = findViewById<EditText>(R.id.new_contact_phone).text.toString().trim()
        val name = listOf(firstName, lastName).filter { it.isNotEmpty() }.joinToString(" ")

        if (firstName.isEmpty()) {
            setSavingEnabled(true)
            Toast.makeText(this, "Please enter a first name", Toast.LENGTH_SHORT).show()
            return
        }
        if (phoneNumber.isEmpty()) {
            setSavingEnabled(true)
            Toast.makeText(this, "Please enter a phone number", Toast.LENGTH_SHORT).show()
            return
        }
        val internationalPhone = if (phoneNumber.startsWith("+")) {
            phoneNumber
        } else {
            val countryCallingCode = countryCode.filter(Char::isDigit)
            if (countryCallingCode.isEmpty()) {
                setSavingEnabled(true)
                Toast.makeText(this, "Please enter a country code", Toast.LENGTH_SHORT).show()
                return
            }
            "+$countryCallingCode$phoneNumber"
        }
        val phone = try {
            val phoneNumberUtil = PhoneNumberUtil.getInstance()
            val parsedPhone = phoneNumberUtil.parse(internationalPhone, null)
            if (!phoneNumberUtil.isValidNumber(parsedPhone)) {
                setSavingEnabled(true)
                Toast.makeText(this, "Please enter a valid phone number", Toast.LENGTH_SHORT).show()
                return
            }
            phoneNumberUtil.format(parsedPhone, PhoneNumberUtil.PhoneNumberFormat.E164)
        } catch (_: NumberParseException) {
            setSavingEnabled(true)
            Toast.makeText(this, "Please enter a valid phone number", Toast.LENGTH_SHORT).show()
            return
        }

        val accountManager = AccountManager.get(this)
        val accounts = accountManager.accounts
        val account = accounts.firstOrNull()

        val ops = ArrayList<ContentProviderOperation>()
        val rawContactInsert = ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
        if (account != null) {
            rawContactInsert.withValue(ContactsContract.RawContacts.ACCOUNT_NAME, account.name)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, account.type)
        } else {
            rawContactInsert.withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
        }
        ops.add(rawContactInsert.build())

        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
            .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
            .withValue(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
            .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, firstName)
            .withValue(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME, lastName)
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
            // Fallback to system insert intent if content provider batch insert fails (e.g., local/SIM account restriction)
            try {
                val intent = Intent(Intent.ACTION_INSERT).apply {
                    type = ContactsContract.Contacts.CONTENT_TYPE
                    putExtra(ContactsContract.Intents.Insert.NAME, name)
                    putExtra(ContactsContract.Intents.Insert.PHONE, phone)
                }
                startActivity(intent)
                finish()
            } catch (_: Exception) {
                setSavingEnabled(true)
                Toast.makeText(this, "Failed to save contact: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setSavingEnabled(enabled: Boolean) {
        isSaving = !enabled
        findViewById<Button>(R.id.btn_save_contact).isEnabled = enabled
    }

    private fun temporaryFixForEdges(rootView: View) {
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { view, insets ->
            val barsAndContact = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )

            view.setPadding(
                barsAndContact.left,
                barsAndContact.top,
                barsAndContact.right,
                barsAndContact.bottom
            )
            insets
        }
    }

}
