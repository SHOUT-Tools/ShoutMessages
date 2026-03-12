import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import junit.framework.TestCase.assertEquals
import org.gisa.shout.handshake.Keystore
import org.junit.Before
import org.junit.Test
import org.operatorfoundation.madh.MADH

class KeystoreTests {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = getInstrumentation().targetContext
    }

    @Test
    fun storeAndRetrieve() {
        val aliceKeypair = MADH.generateKeypair()
        val bobKeypair = MADH.generateKeypair()

        val sessionId = 0

        val expectedKeystore = Keystore(
            sessionId = sessionId,
            address = "+123456789",
            publicKey = aliceKeypair.publicKey.bytes,
            privateKey = aliceKeypair.privateKey.bytes,
            remotePublicKey = bobKeypair.publicKey.bytes
        )

        expectedKeystore.save(context)

        val outputKeystore = Keystore.get(context, sessionId)

        assertEquals(expectedKeystore, outputKeystore)
    }
}
