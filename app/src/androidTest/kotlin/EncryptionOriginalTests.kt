//import android.content.Context
//import androidx.test.ext.junit.runners.AndroidJUnit4
//import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
//import org.gisa.shout.encryption.AesGcmCipher
//import org.gisa.shout.services.codec.DecodingUtils
//import org.gisa.shout.services.codec.ThreadId
//import org.gisa.shout.services.session.HandshakeOriginalUtils
//import org.gisa.shout.services.encryption.SecureStorageUtilsOriginal
//import org.gisa.shout.services.encryption.EncryptionOriginalUtils
//import org.junit.After
//import org.junit.Assert
//import org.junit.Before
//import org.junit.Test
//import org.junit.runner.RunWith
//
//@RunWith(AndroidJUnit4::class)
//class EncryptionOriginalTests {
//    lateinit var context: Context
//    lateinit var encryptionUtils: EncryptionOriginalUtils
//    lateinit var handshakeUtils: HandshakeOriginalUtils
//    lateinit var shoutUtils: DecodingUtils
//    lateinit var prefs: SecureStorageUtilsOriginal
//
//    private val MOCK_SHORT_TEXT = "Hello. I'm Joe Pera."
//    val THREAD_ID_ON_ALICES_PHONE: ThreadId = 9999
//    val THREAD_ID_ON_BOBS_PHONE: ThreadId = 10000
//
//    @Before
//    fun initialize() {
//        context = getInstrumentation().targetContext
//        encryptionUtils = EncryptionOriginalUtils(context)
//        handshakeUtils = HandshakeOriginalUtils(context)
//        shoutUtils = DecodingUtils(context)
//        prefs = SecureStorageUtilsOriginal(context)
//        prefs.clear()
//    }
//
//    // TODO: Consistent key vs. text scheme for this
//    @Test
//    fun getAndRetrieveSimpleDataFromSecureStorage() {
//        val threadId = 0L
//        val testKey = "TEST"
//        Assert.assertEquals(2, 2)
//        prefs.putTestKey(testKey, threadId)
//        val output = prefs.getTestKey(threadId)
//        Assert.assertEquals(testKey, output)
//    }
//
//    @Test
//    fun getAndRetrieveKeypairFromSecureStorage() {
//        val threadId = 0L
//
//        val newKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()
//        prefs.putLongtermKeypairForConvo(newKeyPair!!, threadId)
//
//        val retrievedPublicKey = prefs.getLongtermPublicKeyForConvo(threadId)
//        val retrievedPrivateKey = prefs.getLongtermPrivatekeyForConvo(threadId)
//
//        Assert.assertTrue(retrievedPublicKey.equals(newKeyPair.public))
//        Assert.assertTrue(retrievedPrivateKey.equals(newKeyPair.private))
//    }
//
//    @Test
//    fun encryptDecrypt() {
//
//        try {
//
//            val aliceKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()
//
//            prefs.putLongtermKeypairForConvo(aliceKeyPair!!, THREAD_ID_ON_ALICES_PHONE)
//
//            val bobKeyPair = handshakeUtils.issuePublicAndPrivateKeysForHandshake()
//
//            prefs.putLongtermKeypairForConvo(bobKeyPair!!, THREAD_ID_ON_BOBS_PHONE)
//
//            val alicePublicKey = prefs.getLongtermPublicKeyForConvo(THREAD_ID_ON_ALICES_PHONE)
//
//            val alicePrivateKey = prefs.getLongtermPrivatekeyForConvo(THREAD_ID_ON_ALICES_PHONE)
//
//            val bobPublicKey = prefs.getLongtermPublicKeyForConvo(THREAD_ID_ON_BOBS_PHONE)
//
//            val bobPrivateKey = prefs.getLongtermPrivatekeyForConvo(THREAD_ID_ON_BOBS_PHONE)
//
//            val aliceMessageKey = handshakeUtils.combineKeysIntoSharedSecret(alicePrivateKey, bobPublicKey)
//            val bobMessageKey = handshakeUtils.combineKeysIntoSharedSecret(bobPrivateKey, alicePublicKey)
//
////            Assert.assertTrue(aliceMessageKey!!.equals(bobMessageKey))
//
//            prefs.putLatestMessageKey(aliceMessageKey!!, THREAD_ID_ON_ALICES_PHONE)
//            prefs.putLatestMessageKey(bobMessageKey!!, THREAD_ID_ON_BOBS_PHONE)
//
//            val plaintext = MOCK_SHORT_TEXT
//            val plaintextBytes = MOCK_SHORT_TEXT.toByteArray()
//
//            val messageKey = prefs.getLatestMessageKey(THREAD_ID_ON_BOBS_PHONE)
//            Assert.assertNotNull(messageKey)
//
//            val bobsCipher = AesGcmCipher(THREAD_ID_ON_BOBS_PHONE, context)
//
//            val ciphertext = bobsCipher.doEncrypt(plaintextBytes)
//
//            val alicesCipher = AesGcmCipher(THREAD_ID_ON_ALICES_PHONE, context)
//            val decryptedBytes = alicesCipher.doDecrypt(ciphertext)
//
//            Assert.assertTrue(plaintextBytes.contentEquals(decryptedBytes))
//
//            val decryptedText = decryptedBytes.decodeToString()
//
//            Assert.assertEquals(plaintext, decryptedText)
//        } catch(e: Exception) {
//            print(e.message)
//        }
//    }
//
//    @After
//    fun tearDown() {
//        prefs.clear()
//    }
//
//}
