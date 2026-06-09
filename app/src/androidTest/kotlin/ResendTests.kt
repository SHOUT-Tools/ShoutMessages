import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry.getInstrumentation
import org.fossify.messages.extensions.missingSegmentsUtils
import org.gisa.shout.utils.misc.TimeUtils
import org.gisa.shout.utils.retry.MissingSegmentsUtils
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ResendTests {

    lateinit var context: Context
    lateinit var missingSegmentsUtils: MissingSegmentsUtils
    lateinit var timeUtils: TimeUtils

    var resendRequestSMS: String? = ""

    val ALICE_BUFFER_ID = 1
    val MISSING_SEGMENTS_INDICES = listOf<Int>(2, 4)

    @Before
    fun setup() {
        context = getInstrumentation().targetContext
        missingSegmentsUtils = context.missingSegmentsUtils
    }

    @Test
    fun bobBuildsResendRequest() {
        // "I'm going to need parts 2 and 4 of 5 parts"
        val requestSms = missingSegmentsUtils.buildResendRequest(
            ALICE_BUFFER_ID,
            MISSING_SEGMENTS_INDICES
        )

        Assert.assertNotNull(requestSms)
    }

    fun aliceProcessesResendRequest() {

    }



}
