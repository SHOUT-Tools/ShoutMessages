package setup

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.handshakeUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.models.Message
import org.gisa.shout.services.codec.ThreadId
import org.junit.Assert
import javax.crypto.interfaces.PBEKey


class TestUtils(context: Context) {

    val context = getInstrumentation().targetContext

    val handshakeUtils = context.handshakeUtils
    val prefs = context.securePrefs
    var aliceMessageKeyPassword: String? = null
    var bobMessageKeyPassword: String? = null

    fun setupAliceAndBobKeysOK(aliceThreadId: ThreadId, bobThreadId: ThreadId) {

        val aliceKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(aliceKeyPair!!, aliceThreadId)

        val bobKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(bobKeyPair!!, bobThreadId)

        val alicePublicKey = prefs.getLongtermPublicKeyForConvo(aliceThreadId)

        val alicePrivateKey = prefs.getLongtermPrivatekeyForConvo(aliceThreadId)

        val bobPublicKey = prefs.getLongtermPublicKeyForConvo(bobThreadId)

        val bobPrivateKey = prefs.getLongtermPrivatekeyForConvo(bobThreadId)

        val aliceMessageKey = handshakeUtils.combineKeysIntoSharedSecret(alicePrivateKey, bobPublicKey) as PBEKey
        val bobMessageKey = handshakeUtils.combineKeysIntoSharedSecret(bobPrivateKey, alicePublicKey) as PBEKey

        aliceMessageKeyPassword = String(aliceMessageKey.password)
        bobMessageKeyPassword = String(bobMessageKey.password)

        Assert.assertTrue(aliceMessageKeyPassword == bobMessageKeyPassword)

        prefs.putLatestMessageKey(aliceMessageKey, aliceThreadId)
        prefs.putLatestMessageKey(bobMessageKey, bobThreadId)

        val aliceKeyRetrieval = prefs.getLatestMessageKey(aliceThreadId)
        val bobKeyRetrieval = prefs.getLatestMessageKey(bobThreadId)

        Assert.assertNotNull(aliceKeyRetrieval)
        Assert.assertNotNull(bobKeyRetrieval)
    }

}
