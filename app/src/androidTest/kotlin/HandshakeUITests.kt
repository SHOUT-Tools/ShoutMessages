import android.graphics.ColorSpace.match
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.fossify.messages.R
import org.fossify.messages.activities.MainActivity
import org.fossify.messages.activities.shout.NewHandshakeActivity
import org.hamcrest.Matcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.jvm.java


@RunWith(AndroidJUnit4::class)
@LargeTest
class HandshakeUITests() {
    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    val address = "+237690663592"

    @OptIn(ExperimentalCoroutinesApi::class)
    @Before
    fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
//        Intents.init()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    fun waitForView(viewMatcher: Matcher<View>, timeout: Long = 5000): ViewInteraction {
        val startTime = System.currentTimeMillis()
        val endTime = startTime + timeout

        do {
            try {
                val interaction = onView(viewMatcher)
                interaction.check(matches(isDisplayed()))
                return interaction // Found it!
            } catch (e: Exception) {
                Thread.sleep(100) // Small polling interval
            }
        } while (System.currentTimeMillis() < endTime)

        throw Exception("Timed out waiting for view $viewMatcher")
    }

    @Test
    fun handshakeInvitationTest() {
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

        waitForView(withText("Processing..."), timeout = 5000)
        onView(withText("Processing...")).check(matches(isDisplayed()))
        onView(withText("You've started a secure chat with $address. Waiting for them to accept the invite."))
            .check(matches(isDisplayed()))
    }

}
