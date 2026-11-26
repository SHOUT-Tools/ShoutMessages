package Ratchets

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import junit.framework.TestCase
import tools.shout.mobile.handshake.SecureKeystore
import tools.shout.mobile.utils.encryption.EncryptableCurve25519PrivateKey
import org.junit.Before
import org.junit.Test
import org.operatorfoundation.madh.MADH

class KeystoreTests {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
    }

    @Test
    fun storeAndRetrieve() {
        val aliceKeypair = MADH.generateKeypair()
        val bobKeypair = MADH.generateKeypair()

        val sessionId = 0L

        val address = "+123456789"
        val expectedKeystore = SecureKeystore(
            sessionId = sessionId,
            address = address,
            longtermPublicKey = aliceKeypair.publicKey.bytes,
            longtermPrivateKey = EncryptableCurve25519PrivateKey(aliceKeypair.privateKey.bytes),
            remoteEphemeralPublicKey = bobKeypair.publicKey.bytes
        )

        expectedKeystore.save(context)

        val outputKeystore = SecureKeystore.Companion.getLimited(context, address)

        TestCase.assertEquals(expectedKeystore, outputKeystore)

    }
}
