package Ratchets

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import junit.framework.TestCase
import org.gisa.shout.handshake.ShoutKeystore
import org.gisa.shout.utils.encryption.EncryptableCurve25519PrivateKey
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
        val expectedKeystore = ShoutKeystore(
            sessionId = sessionId,
            address = address,
            publicKey = aliceKeypair.publicKey.bytes,
            privateKey = EncryptableCurve25519PrivateKey(aliceKeypair.privateKey.bytes),
            remotePublicKey = bobKeypair.publicKey.bytes
        )

        expectedKeystore.save(context)

        val outputKeystore = ShoutKeystore.Companion.get(context, address)
        TestCase.assertEquals(expectedKeystore.hashCode(), outputKeystore.hashCode())
    }
}
