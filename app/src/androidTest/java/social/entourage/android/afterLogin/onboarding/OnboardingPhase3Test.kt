package social.entourage.android.afterLogin.onboarding

import android.app.Activity
import android.app.Instrumentation
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasComponent
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.api.model.User
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.onboarding.onboard.OnboardingStartActivity
import social.entourage.android.onboarding.onboard.OnboardingZoneChoiceActivity

/**
 * Phase 3 de l'inscription (choix du profil), atteinte sans SMS : compte déjà connecté et
 * OnboardingStartActivity ouverte directement sur l'étape 3, comme le fait HomeFragment
 * pour un utilisateur sans goal.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingPhase3Test : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("onboarding_phase3")
    private lateinit var snapshot: OnboardingAccountSnapshot

    @Before
    fun customSetUp() {
        super.setUp(ApplicationProvider.getApplicationContext())
        checkUserIsLoggedIn()
        snapshot = OnboardingAccountSnapshot.take()
        OnboardingStartActivity.FRAGMENT_NUMBER = 3
        // L'écran suivant (Google Maps / Places) n'est pas l'objet de ce test
        intending(hasComponent(OnboardingZoneChoiceActivity::class.java.name))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
    }

    @After
    fun customTearDown() {
        snapshot.restore()
    }

    @Test
    fun chooseProfileUpdatesGoalAndOpensZoneChoice() {
        ActivityScenario.launch(OnboardingStartActivity::class.java).use {
            onView(withId(R.id.ui_header_title))
                .check(matches(withText(R.string.onboard_welcome_title_phase3)))
            // Aucun profil présélectionné : impossible de continuer
            onView(withId(R.id.ui_onboarding_bt_next)).check(matches(not(isEnabled())))
            screenshot.shoot("etape_1_choix_profil")

            onView(allOf(withText(R.string.option_supported), isDisplayed())).perform(click())
            onView(withId(R.id.ui_onboarding_bt_next)).check(matches(isEnabled()))
            screenshot.shoot("etape_2_profil_selectionne")

            onView(withId(R.id.ui_onboarding_bt_next)).perform(click())

            awaitAssertion {
                intended(
                    allOf(
                        hasComponent(OnboardingZoneChoiceActivity::class.java.name),
                        hasExtra(EXTRA_USER_TYPE, OnboardingZoneChoiceActivity.UserType.ENTOUR.name)
                    )
                )
            }
            assertEquals(User.USER_GOAL_NEIGHBOUR, OnboardingAccountSnapshot.fetchMe().goal)
        }
    }

    private companion object {
        /** Clé privée de OnboardingZoneChoiceActivity. */
        const val EXTRA_USER_TYPE = "extra_user_type"
    }
}
