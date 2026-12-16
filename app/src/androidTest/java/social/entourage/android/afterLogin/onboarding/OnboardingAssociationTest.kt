package social.entourage.android.afterLogin.onboarding

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.onboarding.onboard.OnboardingAssociationChoiceActivity
import social.entourage.android.onboarding.onboard.PartnerOnboardingActivity

/**
 * Branches « association » de l'onboarding, limitées à l'affichage : valider ces écrans
 * envoie une demande de rattachement (partners/join) ou crée une association sur le staging,
 * ce que l'app ne permet pas d'annuler. Aucun envoi n'est donc fait ici.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingAssociationTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("onboarding_association")

    @Before
    fun customSetUp() {
        super.setUp(ApplicationProvider.getApplicationContext())
        checkUserIsLoggedIn()
    }

    @Test
    fun associationChoiceLoadsAssociations() {
        val intent = OnboardingAssociationChoiceActivity.newIntent(
            ApplicationProvider.getApplicationContext(), CITY, CITY_LAT, CITY_LNG, CITY_POSTAL_CODE
        )
        ActivityScenario.launch<OnboardingAssociationChoiceActivity>(intent).use {
            onView(withId(R.id.tv_title)).check(matches(isDisplayed()))
            onView(withId(R.id.dropdown_assoc)).check(matches(isDisplayed()))
            // Les boutons sont désactivés pendant le chargement de la liste des associations
            awaitAssertion {
                onView(withId(R.id.button_next)).check(matches(isEnabled()))
            }
            screenshot.shoot("choix_association")
        }
    }

    @Test
    fun partnerOnboardingIsDisplayed() {
        val intent = PartnerOnboardingActivity.newIntent(
            ApplicationProvider.getApplicationContext(), CITY, CITY_LAT, CITY_LNG
        )
        ActivityScenario.launch<PartnerOnboardingActivity>(intent).use {
            onView(withId(R.id.tv_title)).check(matches(isDisplayed()))
            onView(withId(R.id.autoCompletePartnerName)).check(matches(isDisplayed()))
            onView(withId(R.id.button_next)).check(matches(isDisplayed()))
            screenshot.shoot("partenaire")
        }
    }

    private companion object {
        const val CITY = "Strasbourg"
        const val CITY_LAT = 48.5734
        const val CITY_LNG = 7.7521
        const val CITY_POSTAL_CODE = "67000"
    }
}
