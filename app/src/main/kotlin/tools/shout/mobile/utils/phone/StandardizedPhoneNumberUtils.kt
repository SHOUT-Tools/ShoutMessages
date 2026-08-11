package tools.shout.mobile.utils.phone

import android.content.Context
import android.telephony.TelephonyManager
import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil

typealias E164PhoneNumber = String

class StandardizedPhoneNumberUtils(val context: Context) {
    fun getDefaultRegion(): String? {
        var countryCode: String? = null

        // Check if network information is available
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
        if (cm != null) {
            // Get the TelephonyManager to access network-related information
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager?
            if (tm != null) {
                // Get the ISO country code from the network
                countryCode = tm.networkCountryIso.uppercase()
            }
        }

        return countryCode
    }


    fun standardizeIntoE164(address: String): E164PhoneNumber {
        var address = address
        val isoRegion = getDefaultRegion()
        if(address.startsWith("0"))
            address = address.substring(1)

        address = address.replace("%2B".toRegex(), "+")
            .replace("-".toRegex(), "")
            .replace("%20".toRegex(), "")
            .replace(" ".toRegex(), "")

        if (address.length < 5) return address
        val phoneNumberUtil = PhoneNumberUtil.getInstance()

        var outputNumber = address

        try {
            val phoneNumber = phoneNumberUtil.parse(address, isoRegion)

            val nationalNumber = phoneNumber.nationalNumber
            val countryCode = phoneNumber.countryCode.toLong()

            return "+$countryCode$nationalNumber"
        } catch (e: NumberParseException) {
            if (e.errorType == NumberParseException.ErrorType.INVALID_COUNTRY_CODE) {
                address = outputNumber
                    .replace("sms[to]*:".toRegex(), "")
                    .replaceFirst("^0+".toRegex(), "")
                outputNumber = if (isoRegion != null && address.startsWith(isoRegion)) {
                    "+$address"
                } else {
                    "+$isoRegion$address"
                }
                return outputNumber
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return address
    }

    fun isValidNumber(address: String): Boolean {
        val phoneNumberUtil = PhoneNumberUtil.getInstance()
        val phoneNumber = phoneNumberUtil.parse(address, getDefaultRegion())
        return phoneNumberUtil.isValidNumber(phoneNumber)
    }

}
