import android.content.Context
import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import kotlinx.coroutines.test.runTest
import org.fossify.messages.extensions.missingSegmentsUtils
import org.fossify.messages.extensions.shoutMessageSegmentsDb
import org.fossify.messages.extensions.transportDecodingUtils
import org.fossify.messages.extensions.transportEncodingUtils
import org.fossify.messages.interfaces.SecureMessageSegmentsDao
import tools.shout.mobile.Constants.MAX_CONTENT_BYTES_PER_PART
import tools.shout.mobile.MESSAGE_DIRECTION_OUTGOING
import tools.shout.mobile.models.SecureMessageSegment
import tools.shout.mobile.utils.codec.TransportDecodingUtils
import tools.shout.mobile.utils.codec.TransportEncodingUtils
import tools.shout.mobile.utils.misc.Timestamp
import tools.shout.mobile.utils.retry.MissingSegmentsUtils
import tools.shout.mobile.utils.retry.ResendUtils
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.fossify.messages.R
import org.fossify.messages.extensions.reassemblyUtils
import org.fossify.messages.extensions.resendUtils
import org.fossify.messages.extensions.shoutBuffersDb
import org.fossify.messages.interfaces.SecureBuffersDao
import tools.shout.mobile.models.ShoutMessageCompletionStatus
import tools.shout.mobile.utils.codec.MessageId
import tools.shout.mobile.utils.codec.ReassemblyUtils
import tools.shout.mobile.utils.codec.BufferId
import tools.shout.mobile.utils.retry.ResendRequest
import org.junit.After

@RunWith(AndroidJUnit4::class)
class IncompleteMessageTests {

    lateinit var context: Context
    lateinit var resendUtils: ResendUtils
    lateinit var reassemblyUtils: ReassemblyUtils
    lateinit var segmentsDb: SecureMessageSegmentsDao
    lateinit var buffersDb: SecureBuffersDao
    lateinit var missingSegmentsUtils: MissingSegmentsUtils
    lateinit var transportDecodingUtils: TransportDecodingUtils
    lateinit var transportEncodingUtils: TransportEncodingUtils

    val ALICE_MESSAGE_IDENTIFIER_ID = 1
    var bufferId: BufferId? = null
    val ALICE_PHONE = "+18056440275"

    val MISSING_PART_IDS = listOf(2, 4)

    @Before
    fun setup() {
        context = getInstrumentation().targetContext
        segmentsDb = context.shoutMessageSegmentsDb
        buffersDb = context.shoutBuffersDb
        missingSegmentsUtils = context.missingSegmentsUtils
        transportDecodingUtils = context.transportDecodingUtils
        transportEncodingUtils = context.transportEncodingUtils
        resendUtils = context.resendUtils
        reassemblyUtils = context.reassemblyUtils

        setupOutgoingAliceSegments()
        setupSequenceOnBobsPhone()
    }

    private fun setupOutgoingAliceSegments() = runTest {
        getSMSTextsDeliveringImage().map {
            segmentsDb.insertOrUpdate(it)
        }
    }

    private fun setupSequenceOnBobsPhone() = runTest {
        val newSequence = getSMSTextsDeliveringImage().first().toBuffer()
        buffersDb.insertOrUpdate(newSequence)
        bufferId = newSequence.id
    }

    private fun getSMSTextsDeliveringImage(): List<SecureMessageSegment> {
        val imageBytes = context.resources.openRawResource(R.raw.globe).use {
            it.readBytes()
        }

        val chunks = Base64
            .encodeToString(imageBytes, Base64.NO_WRAP)
            .chunked(MAX_CONTENT_BYTES_PER_PART)

        val segments = chunks.mapIndexed { index, chunk ->
            SecureMessageSegment(
                id = 0,
                messageId = ALICE_MESSAGE_IDENTIFIER_ID,
                index = index,
                concludesMessage = (index == chunks.lastIndex),
                timestampArrivedMs = Timestamp.inMs(),
                content = chunk,
                direction = MESSAGE_DIRECTION_OUTGOING,
                phoneNumber = ALICE_PHONE,
                bufferId = null
            )
        }

        return segments
    }

    @Test
    fun bobBuildsResendRequest() = runTest {
        val allSegments = getSMSTextsDeliveringImage().toMutableList()
        val incompleteSetOfSegments = allSegments.filterIndexed { index, segment ->
            !MISSING_PART_IDS.contains(index)
        }
        val completionState = reassemblyUtils.checkForCompletion(incompleteSetOfSegments)

        Assert.assertTrue(completionState is ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts)

        val incompleteState = completionState as ShoutMessageCompletionStatus.IncompleteFinishedWithMissingParts

        val bobsRequest = ResendRequest(
            ALICE_MESSAGE_IDENTIFIER_ID,
            incompleteState.missingPartsIndices
        )
        Assert.assertNotNull(bobsRequest)

        val bobsRequestAsBase64EncodedSMSText = bobsRequest.getSMSText()

        val seemsLikeResendRequest = resendUtils.isResendRequest(bobsRequestAsBase64EncodedSMSText)
        Assert.assertTrue(seemsLikeResendRequest)

        val decodedResendRequest = ResendRequest.fromSMSString(bobsRequestAsBase64EncodedSMSText)

        Assert.assertNotNull(decodedResendRequest)
        Assert.assertTrue(decodedResendRequest!!.missingIndices == bobsRequest.missingIndices)

        val segments = segmentsDb.getRequestedMessageSegments(decodedResendRequest!!.messageId, decodedResendRequest!!.missingIndices)

        Assert.assertTrue(segments.count() == 2)
    }

    private fun getMessageId(): MessageId {
        return getSMSTextsDeliveringImage().first().messageId
    }

    @Test
    fun bobDecidesWhetherSequenceIsFreshEnough() = runTest {
        val buffer = buffersDb.getBufferByMessageId(
            getMessageId(),
            phoneNumber = ALICE_PHONE
        )
        Assert.assertNotNull(buffer)
        Assert.assertTrue(!buffer!!.startedTooLongAgo)
        Assert.assertTrue(!buffer.hasntUpdatedInTooLong)
    }

    @After
    fun teardown() = runTest {
        buffersDb.clear()
        segmentsDb.clear()
    }

}
