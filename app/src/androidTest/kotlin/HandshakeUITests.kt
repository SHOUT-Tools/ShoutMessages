import android.R.attr.phoneNumber
import android.content.Context
import android.graphics.ColorSpace.match
import android.telephony.SubscriptionManager
import android.view.View
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.ViewInteraction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.matcher.IntentMatchers.hasComponent
import androidx.test.espresso.matcher.ViewMatchers.isClickable
import androidx.test.espresso.matcher.ViewMatchers.isCompletelyDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import junit.framework.TestCase.assertNotNull
import junit.framework.TestCase.assertTrue
import junit.framework.TestCase.fail
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.fossify.messages.R
import org.fossify.messages.activities.MainActivity
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.fossify.messages.extensions.showReceivedMessageNotification
import org.gisa.shout.services.codec.models.ShoutEncodableHandshakeMessage
import org.gisa.shout.services.content.handlers.IncomingHandshakeMessagesUtils
import org.gisa.shout.services.notifications.NotificationUtils
import org.hamcrest.Matcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.timeout
import kotlin.jvm.java


@RunWith(AndroidJUnit4::class)
@LargeTest
class HandshakeUITests() {
    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    val notificationExpectedTimeout = 30000L

    val addresses = arrayOf("+15555215554", "+15555215556")
//    val address = "+15551234567"

    @Before
    fun setup() {
        swipeUpNotifications()

        val defaultSmsDialog = device.wait(
            Until.hasObject(By.textContains("Set Messages_debug as your default SMS app?")),
            3000
        )

        if (defaultSmsDialog) {
            val myApp = device.findObject(By.text("Messages_debug"))
            myApp.click()

            val setButton = device.findObject(By.text("Set as default"))
            setButton.click()
        }

        val securityDialog = device.wait(
            Until.hasObject(By.textContains("Please be aware this project is currently in public alpha. We take security seriously, and we recommend not using this in production till we have conducted a full penetration test. This is scheduled at the start of 2026. Features and APIs may change.")),
            3000
        )
        if(securityDialog) {
            onView(withText("OK, I understand")).perform(click())
        }
    }


    /**
     * This provides a handshake initiation test only.
     *
     * It tests by sending the handshake to the emulator and checking for the notification.
     * The outcomes of the test are if expected behaviour leading to sending a request and the request themselves
     * happen as expected.
     *
     * Allows running on any SDK version.
     */
    @Test
    fun handshakeInvitationTestSingle() {
        val address = getEmulatorPhoneNumber(context)
//        val address = addresses.filterNot{  myNumber == it }.first()

        onView(withId(R.id.no_conversations_placeholder_2))
            .perform(click())
        onView(withId(R.id.new_conversation_address))
            .perform(typeText(address), closeSoftKeyboard())

        onView(withId(R.id.new_conversation_confirm))
            .check(matches(isClickable()))
            .perform(click())

        onView(withText("Invite $address to a private chat."))
            .check(matches(isDisplayed()))

        onView(withId(R.id.proceed_button))
            .check(matches(isDisplayed()))
            .perform(click())

        onView(withText("Processing...")).check(matches(isDisplayed()))
        onView(withText("You've started a secure chat with $address. Waiting for them to accept the invite."))
            .check(matches(isDisplayed()))

        assertTrue(hasInvitationNotification())
    }


    /**
     * This provides a handshake and acceptance test.
     * It requires 2 devices fitting the emulator phone number category (+155-521-555x).
     *
     * It tests by sending emulator-0 sending a handshake request to emulator-1.
     * Next it test for received notifications in emulator and proceeds to accept request.
     * Accepting the request also test if the acceptance windows matches what's required.
     *
     * The outcomes of the test are if expected behaviour leading to sending a request and the request themselves
     * happen as expected. Second outcome is receiving request behaviour works as ideally expected.
     *
     * Allows running on any SDK version but for full simulations SDK <= 29 should be used.
     */
    @Test
    fun handshakeInvitationTestDouble() {
        val myNumber = getEmulatorPhoneNumber(context)
        val address = addresses.filterNot{  myNumber == it }.first()

        if(addresses.first() == myNumber) {
            onView(withId(R.id.no_conversations_placeholder_2))
                .perform(click())
            onView(withId(R.id.new_conversation_address))
                .perform(typeText(address), closeSoftKeyboard())

            onView(withId(R.id.new_conversation_confirm))
                .check(matches(isClickable()))
                .perform(click())

            onView(withText("Invite $address to a private chat."))
                .check(matches(isDisplayed()))

            onView(withId(R.id.proceed_button))
                .check(matches(isDisplayed()))
                .perform(click())

            onView(withText("Processing...")).check(matches(isDisplayed()))
            onView(withText("You've started a secure chat with $address. Waiting for them to accept the invite."))
                .check(matches(isDisplayed()))

            while(true){}
        }
        else {
            if(hasInvitationNotification()) {
                val notificationExpectedText = "has invited you to set up a private conversation."
                val notification = device.findObject(By.textContains(notificationExpectedText))
                notification.click()

                onView(withText("Accept Invite"))
                    .check(matches(isDisplayed()))
                onView(withText("Press the button to accept this invitation to a secure Shout chat."))
                    .check(matches(isDisplayed()))
                onView(withText("Accept invitation"))
                    .check(matches(isDisplayed()))
                    .perform(click())
                while(true){}
            } else {
                fail("Notification failed to come")
            }
        }
    }

    fun hasAcceptanceNotification() : Boolean {
        val notificationExpectedTitle = "Invitation to a secure Shout chat"
        device.openNotification()

        return device.wait(
            Until.hasObject(By.textContains(notificationExpectedTitle)),
            notificationExpectedTimeout
        )
    }

    fun hasInvitationNotification() : Boolean {
        val notificationExpectedTitle = "Invitation to a secure Shout chat"
        device.openNotification()

        return device.wait(
            Until.hasObject(By.textContains(notificationExpectedTitle)),
            notificationExpectedTimeout
        )
    }

    fun getEmulatorPhoneNumber(context: Context): String? {
        val subscriptionManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
        try {
            val info = subscriptionManager.activeSubscriptionInfoList
            if (info != null && info.isNotEmpty()) {
                return info[0].number
            }
        } catch (e: SecurityException) {
            e.printStackTrace()
        }

        return "Number Not Found"
    }

    fun swipeUpNotifications() {
        val width = device.displayWidth
        val height = device.displayHeight
        val startX = width / 2
        val startY = (height * 0.8).toInt()
        val endY = (height * 0.2).toInt()

        device.swipe(startX, startY, startX, endY, 10)
    }


}
