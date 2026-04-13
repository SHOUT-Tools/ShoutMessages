package setup

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.models.shout.ThreadId


class TestUtils(context: Context) {

    val context = getInstrumentation().targetContext

    val handshakeUtils = context.keyAgreementUtils
    val prefs = context.securePrefs
    var aliceMessageKeyPassword: String? = null
    var bobMessageKeyPassword: String? = null

    fun setupAliceAndBobKeysOK(
        aliceThreadId: ThreadId,
        bobThreadId: ThreadId,
        aliceAddress: String,
        bobAddress: String
    ) {

        val aliceKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(aliceKeyPair!!, aliceThreadId, bobAddress)

        val bobKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(bobKeyPair!!, bobThreadId, aliceAddress)

//        val alicePublicKey = prefs.getLongtermLocalPublicKeyForConvo(aliceThreadId)
//
//        val alicePrivateKey = prefs.getLongtermPrivateKeyForConvo(aliceThreadId)
//
//        val bobPublicKey = prefs.getLongtermLocalPublicKeyForConvo(bobThreadId)
//
//        val bobPrivateKey = prefs.getLongtermPrivateKeyForConvo(bobThreadId)

//        val aliceMessageKey = handshakeUtils.combineKeysIntoSharedSecret(alicePrivateKey, bobPublicKey) as PBEKey
//        val bobMessageKey = handshakeUtils.combineKeysIntoSharedSecret(bobPrivateKey, alicePublicKey) as PBEKey
//
//        aliceMessageKeyPassword = String(aliceMessageKey.password)
//        bobMessageKeyPassword = String(bobMessageKey.password)
//
//        Assert.assertTrue(aliceMessageKeyPassword == bobMessageKeyPassword)
//
//        prefs.putLatestMessageKey(aliceMessageKey, aliceThreadId)
//        prefs.putLatestMessageKey(bobMessageKey, bobThreadId)
//
//        val aliceKeyRetrieval = prefs.getLatestMessageKey(aliceThreadId)
//        val bobKeyRetrieval = prefs.getLatestMessageKey(bobThreadId)
//
//        Assert.assertNotNull(aliceKeyRetrieval)
//        Assert.assertNotNull(bobKeyRetrieval)
    }

}
