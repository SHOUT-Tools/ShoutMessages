import android.content.Context
import android.os.Build
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isClickable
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
import junit.framework.TestCase.*
import org.fossify.messages.R
import org.fossify.messages.activities.MainActivity
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random


/**
 * Strongly advice starting the avds with deterministic numbers:
 * For example, an avd running SDK on Pixel_3a, and Pixel 4 would be started as -
 * emulator -avd Pixel_3a -phone-number 15555215554
 * emulator -avd Pixel_4 -phone-number 15555215556
 *
 * Find your avd by running:
 * emulator -list-avds
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class HandshakeUITests() {
    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    val packageName = InstrumentationRegistry.getInstrumentation().targetContext.packageName

    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    val notificationExpectedTimeout = 30000L

//    val addressTemplate = "+1555521555"
//    val addresses = addressTemplate.run {
//        val values = mutableListOf<String>()
//        for(i in 1..9) { values.add("$this${i}") }
//        values
//    }
    /**
     * Please start your avds with these numbers,
     * see instructions in comments above
     */
    val addresses = arrayOf("+15555215554", "+15555215556")

    @Before
    fun setup() {
//        swipeUpNotifications()

        if(Build.VERSION.SDK_INT >= 29) {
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
        } else {
            val defaultSmsDialog = device.wait(
                Until.hasObject(By.textContains("Change SMS app?")),
                3000
            )

            if (defaultSmsDialog) {
                val setButton = device.findObject(By.text("YES"))
                setButton.click()
            }
        }
        val securityDialog = device.wait(
            Until.hasObject(By.textContains("Please be aware this project is currently in public alpha. We take security seriously, and we recommend not using this in production till we have conducted a full penetration test. This is scheduled at the start of 2026. Features and APIs may change.")),
            3000
        )
        if(securityDialog) {
            onView(withText("OK, I understand")).perform(click())
        }
    }

//    @After
//    fun cleanup() {
//        swipeUpNotifications()
//    }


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
     *
     * Findings: ] is an extended ascii character and not part of the default ascii charsets used by SMS.
     * The assumption here is for SDK <= 29 the messages get converted to unicode once an extended ascii character is present.
     * Work around was to patch the handshake to use ascii '>' rather than ']' when in testing mode.
     *
     */
    @Test
    fun handshakeInvitationTestDouble() {
        val myNumber = getEmulatorPhoneNumber(context)
        val address = addresses.filterNot{  myNumber == it }.first()
//        val address = addresses.filterNot{  myNumber == it }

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

            hasAcceptance()
        }
        else {
            if(hasInvitationNotification()) {
                val notificationExpectedText = "has invited you to set up a private conversation."
                val notification = device.findObject(By.textContains(notificationExpectedText))
                notification.click()


                val acceptanceScreen = device.wait(
                    Until.findObject(By.textContains("Accept invitation")), notificationExpectedTimeout)
                assertNotNull(acceptanceScreen)
                acceptanceScreen.click()
//                onView(withText("Accept Invite"))
//                    .check(matches(isDisplayed()))
//                onView(withText("Press the button to accept this invitation to a secure Shout chat."))
//                    .check(matches(isDisplayed()))
//                onView(withText("Accept invitation"))
//                    .perform(click())

                hasAcceptance()
            } else {
                fail("Notification failed to come")
            }
        }
    }

    fun hasAcceptance() {
        val acceptanceScreenMatchingText = "They Match"
        val acceptanceScreen = device.wait(
            Until.findObject(By.textContains(acceptanceScreenMatchingText)), notificationExpectedTimeout)
        assertNotNull(acceptanceScreen)

        onView(withText(acceptanceScreenMatchingText))
            .check(matches(isDisplayed()))
    }

    @Test
    fun canSendDefaultsChatsTest() {
        val myNumber = getEmulatorPhoneNumber(context)
        assertFalse(myNumber.isNullOrEmpty())

        val stringAddress = addresses.filterNot { it == myNumber }
            .joinToString(";")

        assertFalse(stringAddress.contains(myNumber!!))

        val min = 1.0
        val max = 10.0
        val randomNumber = Random.nextDouble(from = min, until = max)

        val notificationExpectedBody = "AndroidJUnit:"
        val message = "$notificationExpectedBody $randomNumber $myNumber"
        sendSimpleMessage(stringAddress, message)
//        device.pressBack()

        if(Build.VERSION.SDK_INT < 29) Thread.sleep(5000)
        device.openNotification()
        val notification = device.wait(Until.findObject(By.pkg(packageName)), notificationExpectedTimeout)
        if(notification == null) {
            fail("Failed to get notification")
        }

        val notificationExpectedTitle = "+1555521555"
        val titleObject = device.wait(
            Until.findObject( By.textContains(notificationExpectedTitle)), notificationExpectedTimeout)
        assertNotNull(titleObject)

        val bodyObject = device.wait(
            Until.findObject( By.textContains(notificationExpectedBody)), notificationExpectedTimeout)
        assertNotNull(bodyObject)

        val notificationAddress = titleObject?.text
        assertNotNull(notificationAddress)
        assertTrue(notificationAddress!!.contains(notificationExpectedTitle))

        val notificationBody = bodyObject?.text
        assertNotNull(notificationBody)

        val whoAmIisAlice = randomNumber < notificationBody!!.split(" ")[1].toDouble()
        Log.d("HandshakeUITests", "Random number: $randomNumber, received $notificationBody, isAlice $whoAmIisAlice")

        Thread.sleep(10000)
    }

    fun sendSimpleMessage(address: String, message: String) {
        onView(withText("Default Chats"))
            .check(matches(isDisplayed()))
            .perform(click())

        onView(withId(R.id.conversations_fab))
            .check(matches(isDisplayed()))
            .perform(click())


        onView(withId(R.id.new_conversation_address))
            .perform(replaceText(address), closeSoftKeyboard())

        onView(withId(R.id.new_conversation_confirm))
            .check(matches(isClickable()))
            .perform(click())

        onView(withId(R.id.thread_type_message))
            .check(matches(isClickable()))
            .perform(replaceText(message), closeSoftKeyboard())

        onView(withId(R.id.thread_send_message))
            .check(matches(isClickable()))
            .perform(click())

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
            if (!info.isNullOrEmpty()) {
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
