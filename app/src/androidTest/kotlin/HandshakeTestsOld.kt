import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.bouncycastle.jce.provider.BouncyCastleProvider
//import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.fossify.messages.extensions.keyAgreementUtils
import org.fossify.messages.extensions.securePrefs
import org.fossify.messages.models.shout.ThreadId
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.security.Security

class HandshakeTestsOld() {
    val context = getInstrumentation().targetContext

    val keyAgreementUtils = context.keyAgreementUtils
    val prefs = context.securePrefs

    val THREAD_ID_ON_ALICES_PHONE: ThreadId = 9999
    val THREAD_ID_ON_BOBS_PHONE: ThreadId = 10000

    @Before
    fun setUp() {
        Security.addProvider(BouncyCastleProvider())
    }

    // Shout 1.5 technique

    @Test
    fun setupAliceAndBobKeysOK() {

        val aliceKeyPair = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(aliceKeyPair!!, THREAD_ID_ON_ALICES_PHONE)

        val bobKeyPair = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(bobKeyPair!!, THREAD_ID_ON_BOBS_PHONE)

        val alicePublicKey = prefs.getLongtermPublicKeyForConvo(THREAD_ID_ON_ALICES_PHONE)

        val alicePrivateKey = prefs.getLongtermPrivatekeyForConvo(THREAD_ID_ON_ALICES_PHONE)

        val bobPublicKey = prefs.getLongtermPublicKeyForConvo(THREAD_ID_ON_BOBS_PHONE)

        val bobPrivateKey = prefs.getLongtermPrivatekeyForConvo(THREAD_ID_ON_BOBS_PHONE)

        val info = "SetupAliceAndBobKeysOK".encodeToByteArray()
        val salt = "SHOUT v1.5".encodeToByteArray() + alicePublicKey.bytes + bobPublicKey.bytes
        val aliceMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(
            alicePrivateKey, bobPublicKey, salt, info)
        val bobMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(
            bobPrivateKey, alicePublicKey, salt, info)

        Assert.assertArrayEquals(aliceMessageKey, bobMessageKey)

        prefs.putLatestMessageKey(aliceMessageKey!!, THREAD_ID_ON_ALICES_PHONE)
        prefs.putLatestMessageKey(bobMessageKey!!, THREAD_ID_ON_BOBS_PHONE)

        val aliceKeyRetrieval = prefs.getLatestMessageKey(THREAD_ID_ON_ALICES_PHONE)
        val bobKeyRetrieval = prefs.getLatestMessageKey(THREAD_ID_ON_BOBS_PHONE)

        Assert.assertNotNull(aliceKeyRetrieval)
        Assert.assertNotNull(bobKeyRetrieval)
    }

    @Test
    fun setupAliceAndBobShoutRelationship() {

    }

    @Test
    fun setupAliceAndBobHandshakeMessages() {

    }

    fun clearKeys() {
        prefs.clear()
    }
}
