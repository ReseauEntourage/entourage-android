package social.entourage.android.afterLogin.enhanced_onboarding

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import org.hamcrest.Matchers.anyOf
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import org.hamcrest.Matchers.not
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.enhanced_onboarding.EnhancedOnboarding

@RunWith(AndroidJUnit4::class)
@MediumTest
class EnhancedOnboardingTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("enhanced_onboarding")

    @get:Rule
    val activityRule = ActivityScenarioRule(EnhancedOnboarding::class.java)

    @Before
    fun setUp() {
        activityRule.scenario.onActivity { activity ->
            super.setUp(activity)
        }
    }

    @Test
    fun testEnhancedOnboardingContainerAndBackButtonAreDisplayed() {
        // Container is displayed
        onView(withId(R.id.fragment_container)).check(matches(isDisplayed()))

        // Back button is hidden on initial step (OnboardingPresentationFragment)
        onView(withId(R.id.btn_back)).check(matches(not(isDisplayed())))
        screenshot.shoot("etape_1_presentation")

        // Second step: interests (OnboardingInterestFragment) now comes right after the presentation
        onView(withId(R.id.button_start)).perform(scrollTo(), click())
        onView(withId(R.id.btn_back)).check(matches(isDisplayed()))
        onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_interest_title)))
        screenshot.shoot("etape_2_interests")

        // Third step: mutual aid categories (OnboardingCategorieFragment), wording depends on the profile
        onView(withId(R.id.button_start)).perform(scrollTo(), click())
        onView(withId(R.id.tv_title)).check(
            matches(
                anyOf(
                    withText(R.string.onboarding_category_title_neighbour),
                    withText(R.string.onboarding_category_title_alone)
                )
            )
        )
        onView(withId(R.id.tv_description)).check(matches(withText(R.string.onboarding_category_content)))
        screenshot.shoot("etape_3_categories")

        // Fourth step: involvements (OnboardingActionWishesFragment) comes after the categories
        onView(withId(R.id.button_start)).perform(scrollTo(), click())
        onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_action_wish_title)))
        screenshot.shoot("etape_4_wishes")

        // Back goes back one step at a time: involvements -> categories -> interests
        onView(withId(R.id.btn_back)).perform(click())
        onView(withId(R.id.tv_description)).check(matches(withText(R.string.onboarding_category_content)))
        onView(withId(R.id.btn_back)).perform(click())
        onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_interest_title)))
    }
}
