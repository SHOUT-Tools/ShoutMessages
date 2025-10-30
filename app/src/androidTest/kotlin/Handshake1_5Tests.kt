import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.handshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.gisa.shout.services.codec.ThreadId
import org.junit.Test

class Handshake1_5Tests() {
    val context = getInstrumentation().targetContext

    val handshakeUtils = context.handshakeUtils
    val prefs = context.securePrefs

    val THREAD_ID_ON_ALICES_PHONE: ThreadId = 9999
    val THREAD_ID_ON_BOBS_PHONE: ThreadId = 10000

    // Shout 1.5 technique

    @Test
    fun setupAliceAndBobKeysOK() {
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
