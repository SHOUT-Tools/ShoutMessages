import android.content.Context
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import kotlinx.coroutines.test.runTest
import org.fossify.messages.extensions.missingSegmentsUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.transportDecodingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.ShoutMessageSegmentsDao
import org.gisa.shout.Constants.MAX_CONTENT_BYTES_PER_PART
import org.gisa.shout.MESSAGE_DIRECTION_OUTGOING
import org.gisa.shout.models.ShoutMessageSegment
import org.gisa.shout.utils.codec.TransportDecodingUtils
import org.gisa.shout.utils.codec.TransportEncodingUtils
import org.gisa.shout.utils.misc.Timestamp
import org.gisa.shout.utils.retry.MissingSegmentsUtils
import org.gisa.shout.utils.retry.ResendUtils
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.fossify.messages.R
import org.fossify.messages.extensions.resendUtils
import org.fossify.messages.extensions.shoutMessageBufferDB
import org.fossify.messages.interfaces.ShoutMessageReassemblyBufferDao
import org.gisa.shout.utils.codec.MessageIdentityId
import org.gisa.shout.utils.retry.ResendRequest
import org.junit.After

@RunWith(AndroidJUnit4::class)
class ResendTests {

    lateinit var context: Context
    lateinit var resendUtils: ResendUtils
    lateinit var segmentsDb: ShoutMessageSegmentsDao
    lateinit var bufferDb: ShoutMessageReassemblyBufferDao
    lateinit var missingSegmentsUtils: MissingSegmentsUtils
    lateinit var transportDecodingUtils: TransportDecodingUtils
    lateinit var transportEncodingUtils: TransportEncodingUtils

    val ALICE_MESSAGE_IDENTIFIER_ID = 1
    val TEST_REASSEMBLY_ID = 10L
    val MISSING_SEGMENTS_INDICES = listOf(2, 4)
    val TEST_PHONE = "+18056440275"


    @Before
    fun setup() {
        context = getInstrumentation().targetContext
        segmentsDb = context.shoutMessageSegmentsDb
        bufferDb = context.shoutMessageBufferDB
        missingSegmentsUtils = context.missingSegmentsUtils
        transportDecodingUtils = context.transportDecodingUtils
        transportEncodingUtils = context.transportEncodingUtils
        resendUtils = context.resendUtils

        setupOutgoingAliceSegments()
        setupBobBuffer()
    }

    private fun setupOutgoingAliceSegments() = runTest {
        getSMSTextsDeliveringImage().map {
            segmentsDb.insertOrUpdate(it)
        }
    }

    private fun setupBobBuffer() = runTest {
        val newBuffer = getSMSTextsDeliveringImage().first().toReassemblyBuffer()
        bufferDb.insertOrUpdate(newBuffer)
    }

    private fun getSMSTextsDeliveringImage(): List<ShoutMessageSegment> {
        val imageBytes = context.resources.openRawResource(R.raw.globe).use {
            it.readBytes()
        }

        val chunks = Base64
            .encodeToString(imageBytes, Base64.NO_WRAP)
            .chunked(MAX_CONTENT_BYTES_PER_PART)

        val segments = chunks.mapIndexed { index, chunk ->
            ShoutMessageSegment(
                id = 0,
                messageIdentityId = ALICE_MESSAGE_IDENTIFIER_ID,
                index = index,
                concludesMessage = (index == chunks.lastIndex),
                timestampArrivedMs = Timestamp.inMs(),
                content = chunk,
                direction = MESSAGE_DIRECTION_OUTGOING,
                phoneNumber = "555-1212",
                reassemblyBufferId = TEST_REASSEMBLY_ID
            )
        }

        return segments
    }

    @Test
    fun bobBuildsResendRequest() {
        // "I'm going to need parts 2 and 4 of 5 parts"
        val requestSms = missingSegmentsUtils.buildResendRequest(
            ALICE_MESSAGE_IDENTIFIER_ID,
            MISSING_SEGMENTS_INDICES
        )
        Assert.assertNotNull(requestSms)
    }

    @Test
    fun aliceParsesResendRequest() = runTest {
        val requestSms = missingSegmentsUtils.buildResendRequest(
            ALICE_MESSAGE_IDENTIFIER_ID,
            MISSING_SEGMENTS_INDICES
        )

        val seemsLikeResendRequest = resendUtils.isResendRequest(requestSms)
        Assert.assertTrue(seemsLikeResendRequest)

        val resendRequest = ResendRequest.fromSMSString(requestSms)

        Assert.assertNotNull(resendRequest)

        val segments = segmentsDb.getRequestedMessageSegments(resendRequest!!.messageIdentityId, resendRequest!!.indices)

        Assert.assertTrue(segments.count() == 2)
    }

    private fun getBufferIdAKAParentId(): MessageIdentityId {
        return getSMSTextsDeliveringImage().first().messageIdentityId
    }

    @Test
    fun bobDecidesWhetherBufferIsFreshEnough() = runTest {
        val relevantBuffer = bufferDb.getReassemblyBufferFromMessageIdentifierId(
            getBufferIdAKAParentId(),
            phoneNumber = TEST_PHONE
        )

        Assert.assertNotNull(relevantBuffer)
    }



    @After
    fun teardown() = runTest {
        segmentsDb.clear()
    }

}
