package social.entourage.android.afterLogin.onboarding

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.onData
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.RootMatchers.isPlatformPopup
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.hamcrest.Matchers.anything
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.onboarding.onboard.OnboardingZoneChoiceActivity

/**
 * Choix de la zone d'action pendant l'onboarding : recherche Google Places, sélection de la
 * première suggestion, puis enregistrement du rayon et de l'adresse sur le compte de test.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingZoneChoiceTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("onboarding_zone_choice")
    private lateinit var snapshot: OnboardingAccountSnapshot

    @Before
    fun customSetUp() {
        super.setUp(ApplicationProvider.getApplicationContext())
        checkUserIsLoggedIn()
        snapshot = OnboardingAccountSnapshot.take()
    }

    @After
    fun customTearDown() {
        snapshot.restore()
    }

    @Test
    fun pickCityFromSuggestionsSavesZone() {
        val intent = OnboardingZoneChoiceActivity.newIntent(
            ApplicationProvider.getApplicationContext(),
            OnboardingZoneChoiceActivity.UserType.ENTOUR
        )
        ActivityScenario.launch<OnboardingZoneChoiceActivity>(intent).use {
            onView(withId(R.id.tv_title)).check(matches(isDisplayed()))
            screenshot.shoot("etape_1_ecran_zone")

            onView(withId(R.id.autoCompleteCityName)).perform(click())
                .perform(typeText(CITY_QUERY), ViewActions.closeSoftKeyboard())

            // Les suggestions viennent de Google Places, hors de portée de l'idling resource OkHttp.
            // La première requête après installation (démarrage à froid du SDK) dépasse 15 s.
            val suggestionsShown = runCatching {
                awaitAssertion(timeoutMs = 30_000) {
                    onData(anything()).inRoot(isPlatformPopup()).atPosition(0)
                        .check(matches(isDisplayed()))
                }
            }.isSuccess
            if (!suggestionsShown) screenshot.shoot("echec_suggestions")
            assumeTrue("Aucune suggestion Google Places reçue pour « $CITY_QUERY »", suggestionsShown)
            screenshot.shoot("etape_2_suggestions")

            onData(anything()).inRoot(isPlatformPopup()).atPosition(0).perform(click())
            closeSoftKeyboard()

            // Tant que le détail du lieu n'est pas revenu de Places, « Commencer » affiche un toast
            // et reste sur l'écran : on réessaie jusqu'à l'écran de fin. Chaque tentative attend
            // la fin des appels OkHttp (idling resource), donc pas de double envoi.
            awaitAssertion(timeoutMs = 15_000) {
                try {
                    onView(withId(R.id.ui_onboarding_bt_end)).check(matches(isDisplayed()))
                } catch (e: Throwable) {
                    onView(withId(R.id.button_start)).perform(click())
                    throw e
                }
            }
            screenshot.shoot("etape_3_fin_onboarding")
        }

        val saved = OnboardingAccountSnapshot.fetchMe()
        assertTrue(
            "L'adresse du compte doit être la ville choisie, reçu : ${saved.address?.displayAddress}",
            saved.address?.displayAddress.orEmpty().contains(CITY_QUERY, ignoreCase = true)
        )
    }

    private companion object {
        /** Ville stable, reconnue sans ambiguïté par Google Places. */
        const val CITY_QUERY = "Strasbourg"
    }
}
