import android.content.Context
import org.fossify.messages.extensions.handshakeUtils
import org.gisa.shout.services.codec.DecodingUtils
import org.gisa.shout.services.codec.ThreadId
import org.gisa.shout.services.encryption.EncryptionOriginalUtils
import org.gisa.shout.services.encryption.SecureStorageUtilsOriginal
import org.gisa.shout.services.session.HandshakeOriginalUtils

class TestUtils(val context: Context) {

    lateinit var handshakeUtils: HandshakeOriginalUtils
    lateinit var prefs: SecureStorageUtilsOriginal

    val THREAD_ID_ON_ALICES_PHONE: ThreadId = 9999
    val THREAD_ID_ON_BOBS_PHONE: ThreadId = 10000

    init {
        handshakeUtils = context.handshakeUtils
        prefs = SecureStorageUtilsOriginal(context)
    }

    // Shout 1.0 technique
    fun setupAliceAndBobKeys() {
        val aliceKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(aliceKeyPair!!, THREAD_ID_ON_ALICES_PHONE)

        val bobKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(bobKeyPair!!, THREAD_ID_ON_BOBS_PHONE)

        val alicePublicKey = prefs.getLongtermPublicKeyForConvo(THREAD_ID_ON_ALICES_PHONE)

        val alicePrivateKey = prefs.getLongtermPrivatekeyForConvo(THREAD_ID_ON_ALICES_PHONE)

        val bobPublicKey = prefs.getLongtermPublicKeyForConvo(THREAD_ID_ON_BOBS_PHONE)

        val bobPrivateKey = prefs.getLongtermPrivatekeyForConvo(THREAD_ID_ON_BOBS_PHONE)

        val aliceMessageKey = handshakeUtils.combineKeysIntoSharedSecret(alicePrivateKey, bobPublicKey)
        val bobMessageKey = handshakeUtils.combineKeysIntoSharedSecret(bobPrivateKey, alicePublicKey)

//            Assert.assertTrue(aliceMessageKey!!.equals(bobMessageKey))

        prefs.putLatestMessageKey(aliceMessageKey!!, THREAD_ID_ON_ALICES_PHONE)
        prefs.putLatestMessageKey(bobMessageKey!!, THREAD_ID_ON_BOBS_PHONE)

        // TODO: Set up Alice and Bob's Shout relationships too.
    }

    fun clearKeys() {
        prefs.clear()
    }
}
