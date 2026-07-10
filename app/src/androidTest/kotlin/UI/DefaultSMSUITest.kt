package UI

import android.content.Context
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.filters.MediumTest
import androidx.test.platform.app.InstrumentationRegistry
import org.fossify.messages.activities.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.fossify.messages.R


@RunWith(AndroidJUnit4::class)
@LargeTest
class DefaultSMSUITest {
    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test fun activityShows() {
        Thread.sleep(3000);
        onView(withId(R.id.tv_set_as_default))
            .check(matches(isDisplayed()))
    }

}

