package tools.shout.mobile.helpers

import org.operatorfoundation.aes.Ciphertext
import org.operatorfoundation.aes.Nonce
import org.operatorfoundation.madh.Curve25519PublicKey


// TODO: Make sure we have added message number. Anything else?

fun Ciphertext.serializeForSending() : ByteArray {
    // ciphertext = nonce (12 bytes), encrypted(variable), tag(16 bytes)
    return this.nonce.bytes + encrypted + tag
}

// Parse incoming bytes including ephemeral key
fun ByteArray.toCiphertext() : Pair<Curve25519PublicKey, Ciphertext> {
    val publicKey = Curve25519PublicKey(this.take(32).toByteArray())
    val data = this.copyOfRange(32, this.size)
    val ciphertext = Ciphertext(
        nonce = Nonce(data.take(12).toByteArray()),
        encrypted = data.copyOfRange(12, data.size - 16),
        tag = data.takeLast(16).toByteArray()
    )
    return Pair(publicKey, ciphertext)
}
