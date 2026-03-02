package org.gisa.shout.extensions

import android.content.Context
import java.math.BigInteger
import java.security.MessageDigest

fun Context.hash256(data: ByteArray) : ByteArray{
    return MessageDigest.getInstance("SHA-256").run {
        this.digest(data)
    }
}

fun Context.secureCopy(data: ByteArray, length: Int) : ByteArray{
    return data.copyOfRange(0, length).apply {
        data.fill(0)
    }
}

fun Context.bytesToDecimal(bytes: ByteArray): String {
    return BigInteger(bytes).toString()
}
