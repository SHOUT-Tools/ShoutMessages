import android.content.Context
import org.junit.After
import org.junit.Before
import org.junit.Test

class HandshakeTests {
    private lateinit var context: Context
    private lateinit var testUtils: TestUtils

    @Before
    fun initialize() {
        testUtils = TestUtils(context)
        testUtils.setupAliceAndBobKeys()
    }

    @Test
    fun aliceAndBobShakeHands() {
        /**
         * TODO: Besides the 'Handshake' byte, how do we indicate which of these we are lookin at?
         * Is it "i have this but not this, she must be sending me _this_"
         **
         * TODO: Should we use our session ID as a database key?
         *
         * TODO: Should the handshake work if you are away from the app?
         *
         * How does this all look in the database as far as status goes?
         * Maybe the Shout Relationship changes to keep track of these.
         *
         * They say we don't need to keep track of them in the DB? Maybe we do?
         */

        // 1. Alice generates a keypair and session ID. So does Bob.

        // 2. For verification/to request: Alice sends a Hash of her (first) public key.
        // "Here's my 32 byte a.k.a. 64 character hash. Keep this handy. And please send me your own public key."

        // 3. Bob replies with his actual public key and ID. (same)
        // "Here's my 16-byte key and a session ID."

        // 4. Alice then sends her actual public key.
        // "Thanks, here's MY 16-byte key."

        // 5. V: Bob checks if his own hash of her key matches. (to authenticate it right)

    }

    @After
    fun teardown() {
        testUtils.clearKeys()
//        testUtils.clearShoutRelationships()
    }
}
