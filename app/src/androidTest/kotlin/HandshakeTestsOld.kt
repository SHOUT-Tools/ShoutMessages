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

    val aliceAddress = "+237123456789"
    val bobAddress = "+237223456789"

    @Test
    fun setupAliceAndBobKeysOK() {

        val aliceKeyPair = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(aliceKeyPair!!, THREAD_ID_ON_ALICES_PHONE, bobAddress)

        val bobKeyPair = keyAgreementUtils.issuePublicAndPrivateKeysForHandshake()

        prefs.putLongtermKeypairForConvo(bobKeyPair!!, THREAD_ID_ON_BOBS_PHONE, aliceAddress)

        val alicePublicKey = prefs.getLongtermLocalPublicKeyForConvo(THREAD_ID_ON_ALICES_PHONE)

        val alicePrivateKey = prefs.getLongtermPrivateKeyForConvo(THREAD_ID_ON_ALICES_PHONE)

        val bobPublicKey = prefs.getLongtermLocalPublicKeyForConvo(THREAD_ID_ON_BOBS_PHONE)

        val bobPrivateKey = prefs.getLongtermPrivateKeyForConvo(THREAD_ID_ON_BOBS_PHONE)

        val aliceMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(
            bobPublicKey,THREAD_ID_ON_ALICES_PHONE)
        val bobMessageKey = keyAgreementUtils.combineKeysIntoSharedSecret(
            alicePublicKey, THREAD_ID_ON_BOBS_PHONE)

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
