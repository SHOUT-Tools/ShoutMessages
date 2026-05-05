package org.gisa.shout.services

import android.Manifest
import android.app.Activity
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.util.Base64
import android.widget.Button
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import org.gisa.shout.Constants
import java.nio.charset.StandardCharsets
import java.text.MessageFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Random

object UtilsMisc {

    fun timestamp(): Long {
        // Return: time in seconds
        return System.currentTimeMillis() / 1000L
    }

    fun isoDate(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun isoDate(timestamp: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(timestamp * 1000))
    }

    fun printDateTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return sdf.format(Date(timestamp * 1000))
    }

    fun printTimeSince(timestamp: Long): String {
        val secondsSince: Long = timestamp() - timestamp
        val minutes = secondsSince.toInt() / 60
        val hours = minutes / 60
        val days = hours / 24
        if (timestamp == 0L) {
            return ""
        } else if (days > 7) {
            return printDateTime(timestamp)
        } else if (hours > 24) {
            return MessageFormat.format("{0} day(s)", days)
        } else if (minutes > 60) {
            return MessageFormat.format("{0} hour(s)", hours)
        } else if (minutes > 0) {
            return MessageFormat.format("{0} minute(s)", minutes)
        } else {
            return "Just now"
        }
    }

//    fun setupToolbarWithTitle(act: AppCompatActivity, upEnabled: Boolean, title: String?, subtitle: String?) {
//        val toolbar = act.findViewById<Toolbar?>(R.id.toolbar)
//        toolbar.setTitle(title)
//        act.setSupportActionBar(toolbar)
//        val sab = act.getSupportActionBar()
//        sab!!.setDisplayShowHomeEnabled(true)
//        sab.setLogo(R.mipmap.shout_white)
//        sab.setDisplayUseLogoEnabled(true)
//        sab.setTitle(title)
//        if (subtitle != null) sab.setSubtitle(subtitle)
//        sab.setDisplayShowTitleEnabled(true)
//        if (upEnabled) sab.setDisplayHomeAsUpEnabled(true)
//    }

//    fun setupToolbar(act: AppCompatActivity, upEnabled: Boolean) {
//        val title = Constants.APP_NAME
//        setupToolbarWithTitle(act, upEnabled, title, null)
//    }

    fun truncate(text: String, maxLength: Int): String {
        var text = text
        if (text.length > maxLength) {
            text = text.substring(0, maxLength) + "..."
        }
        return text
    }

    fun getRandomString(sizeOfRandomString: Int): String {
        val ALLOWED_CHARACTERS = "0123456789qwertyuiopasdfghjklzxcvbnm"
        val random = Random()
        val sb = StringBuilder(sizeOfRandomString)
        for (i in 0..<sizeOfRandomString) sb.append(ALLOWED_CHARACTERS.get(random.nextInt(ALLOWED_CHARACTERS.length)))
        return sb.toString()
    }

    @ColorInt
    fun colorForMessageId(message_id: Int): Int {
        // message_id (0-255)
        return Color.argb(1.0f, message_id % 3 / 3.0f, message_id % 4 / 4.0f, message_id % 7 / 7.0f)
    }

    private val HEX_ARRAY = "0123456789ABCDEF".toCharArray()

    fun Int.toHexStringWith(digits: Int): String {
        val value = this
        require (digits in 2..3)
        val format = HexFormat {
            upperCase = true
            number {
                removeLeadingZeros = true
                minLength = digits
            }
        }
        return when(digits) {
            2 -> (value and 0xFF).toHexString(format)
            3 -> (value and 0xFFF).toHexString(format)
            else -> (value and 0xff).toHexString(format)
        }

    }


    fun bytesToHex(bytes: ByteArray): String {
        val hexChars = CharArray(bytes.size * 2)
        for (j in bytes.indices) {
            val v = bytes[j].toInt() and 0xFF
            hexChars[j * 2] = HEX_ARRAY[v ushr 4]
            hexChars[j * 2 + 1] = HEX_ARRAY[v and 0x0F]
        }
        return String(hexChars)
    }

    fun hexStringToByteArray(s: String): ByteArray {
        val len = s.length
        val data = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            data[i / 2] = ((s.get(i).digitToIntOrNull(16) ?: -1 shl 4)
            + s.get(i + 1).digitToIntOrNull(16)!! ?: -1).toByte()
            i += 2
        }
        return data
    }

    fun bytesToBase64(bytes: ByteArray?): String? {
        return Base64.encodeToString(bytes, Base64.DEFAULT)
    }

    fun bytesToString(bytes: ByteArray): String {
        return String(bytes, StandardCharsets.UTF_8)
    }

    fun updateClipboardPasteButton(clipboard: ClipboardManager, btnPaste: Button) {
        // If the clipboard doesn't contain data, disable the paste menu item.
        // If it does contain data, decide if you can handle the data.
        // This disables the paste menu item, since the clipboard has data but it is not plain text
        // This enables the paste menu item, since the clipboard contains plain text.
        if (!(clipboard.hasPrimaryClip())) {
            btnPaste.setEnabled(false)
        } else btnPaste.setEnabled(clipboard.getPrimaryClipDescription()!!.hasMimeType(
            ClipDescription.MIMETYPE_TEXT_PLAIN))
    }

    fun hexToInt(hexString: String?): Int {
        return Integer.decode("0x" + hexString)
    }

    fun cleanPhone(phone: String): String {
        var phone = phone
        phone = phone.replace("[^0-9.]".toRegex(), "")
        if (!phone.startsWith("+")) phone = "+" + phone
        return phone
    }

    fun isPackageInstalled(packageName: String, packageManager: PackageManager): Boolean {
        try {
            packageManager.getPackageInfo(packageName, 0)
            return true
        } catch (e: PackageManager.NameNotFoundException) {
            return false
        }
    }

    fun isAndroid9(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
    }

    val requiredPermissionList: MutableList<String?>
        get() {
            val perms: MutableList<String?> = ArrayList<String?>(Constants.SMS_PERMS_REQUIRED)
            if (isAndroid9()) {
                // Android 9 (newer versions use scoped storage and dont need this perm)
                perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            return perms
        }

    fun hasPermissions(activity: Activity, perms: MutableList<String?>): Boolean {
        var haveAll = true
        for (i in perms.indices) {
            val granted = ContextCompat.checkSelfPermission(activity, perms.get(i)!!) == PackageManager.PERMISSION_GRANTED
            if (!granted) haveAll = false
        }
        return haveAll
    }

//    fun hasAllNeededPermissions(activity: Activity): Boolean {
//        return hasPermissions(activity, getRequiredPermissionList())
//    }

    fun nonEmptyString(s: String?): Boolean {
        return s != null && s.length > 0
    }
}
