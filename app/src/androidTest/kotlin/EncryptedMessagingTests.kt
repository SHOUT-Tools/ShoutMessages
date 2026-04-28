//import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
//import org.fossify.messages.extensions.sessionsDb
//import org.gisa.shout.handshake.Keystore
//import org.gisa.shout.services.codec.TransportDecodingUtils
//import org.gisa.shout.services.codec.TransportEncodingUtils
//import org.gisa.shout.services.content.handlers.ShoutSMSCategory
//import org.junit.After
//import org.junit.Before
//import org.junit.Test
//import org.operatorfoundation.madh.MADH
//
//
//
//class EncryptedMessagingTests {
//    val context = getInstrumentation().targetContext
//    val transportEncodingUtils = TransportEncodingUtils(context)
//    val transportDecodingUtils = TransportDecodingUtils(context)
//    val relationshipsDb = context.sessionsDb
//
//
//    val aliceAddress = "+237123456789"
//    val bobAddress = "+237223456789"
//    val aliceSessionId = 9999.toLong()
//    val bobSessionId = 10000.toLong()
//
//    @Before
//    fun setupMockShoutRelationship() {
//        val aliceKeyPair = MADH.generateKeypair()
//        val bobKeyPair = MADH.generateKeypair()
//
//        Keystore(
//            sessionId = aliceSessionId,
//            address = bobAddress,
//            publicKey = aliceKeyPair.publicKey.bytes,
//            privateKey = aliceKeyPair.privateKey.bytes,
//            remotePublicKey = bobKeyPair.publicKey.bytes
//        ).save(context)
//
//        Keystore(
//            sessionId = bobSessionId,
//            address = aliceAddress,
//            publicKey = bobKeyPair.publicKey.bytes,
//            privateKey = bobKeyPair.privateKey.bytes,
//            remotePublicKey = aliceKeyPair.publicKey.bytes
//        ).save(context)
//    }
//
//    @Test
//    fun sendEncryptedMessage() {
//        val simpleTextAliceIsSending = "Hello. I'm Joe Pera."
//
//        val readyToSend = transportEncodingUtils.encodeAndEncrypt(
//            simpleTextAliceIsSending,
//            ShoutSMSCategory.CONTENT_UNCOMPRESSED,
//            bobAddress
//        )
//
//        // Meanwhile on Bob's phone...
//
//        val payload = readyToSend.joinToString("") { it.drop(6) }
//
//        val decoded = transportDecodingUtils.decryptReassembledString(
//            payload,
//            bobSessionId,
//            aliceAddress
//        )
//
//        val numBytesInContentMetadata = 2
//        val minusContentMetadata = decoded.drop(numBytesInContentMetadata)
//        val text = String(minusContentMetadata.toByteArray(), Charsets.UTF_8)
//
//        assert(text == simpleTextAliceIsSending)
//    }
//
//    @After
//    fun teardown() {
//        relationshipsDb.deleteShoutSession(aliceSessionId)
//        relationshipsDb.deleteShoutSession(bobSessionId)
//    }
//}
