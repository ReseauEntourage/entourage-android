package social.entourage.android.afterLogin.events

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.events.joined.EventJoinedActivity
import java.util.Date

/**
 * Écran de confirmation après « Participer » (improve-event-journey, S02-Inscription).
 * L'écran est lancé directement avec les données d'un événement fictif : aucune inscription ni publication réelle
 * n'est faite sur le staging. L'envoi réussi et l'envoi en échec (qui publient dans un vrai événement) ne sont pas couverts.
 */
@RunWith(AndroidJUnit4::class)
class EventJoinedActivityTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("event_joined")

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private fun launch(): ActivityScenario<EventJoinedActivity> {
        checkUserIsLoggedIn()
        val start = Date(System.currentTimeMillis() + 3 * 24 * 3600 * 1000L)
        val intent: Intent = EventJoinedActivity.intent(
            ApplicationProvider.getApplicationContext(),
            eventId = 1,
            title = "Unit test café partagé",
            startsAt = start,
            endsAt = Date(start.time + 2 * 3600 * 1000L),
            address = "12 rue des Lilas, 75011 Paris",
            coverUrl = null,
        )
        // launchActivityForResult : later_closes_the_screen_without_publishing lit le résultat de l'activité
        val scenario = ActivityScenario.launchActivityForResult<EventJoinedActivity>(intent)
        scenario.onActivity { activity -> super.setUp(activity) }
        return scenario
    }

    @Test
    fun confirmation_shows_the_title_the_card_and_the_prefilled_message() {
        launch().use {
            composeTestRule.onNodeWithTag("event_joined_title").assertIsDisplayed()
                .assertTextContains("Vous êtes inscrit", substring = true)
            composeTestRule.onNodeWithTag("event_joined_calendar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("event_joined_message").performScrollTo()
                .assertTextContains("hâte de vous rencontrer", substring = true)
            composeTestRule.onNodeWithTag("event_joined_send").assertIsEnabled()
            screenshot.shoot("confirmation de l'inscription")
        }
    }

    @Test
    fun send_button_is_disabled_when_the_message_is_empty() {
        launch().use {
            composeTestRule.onNodeWithTag("event_joined_message").performScrollTo().performTextClearance()
            composeTestRule.onNodeWithTag("event_joined_send").assertIsNotEnabled()
            screenshot.shoot("champ vide, bouton inactif")
        }
    }

    @Test
    fun later_closes_the_screen_without_publishing() {
        launch().use { scenario ->
            composeTestRule.onNodeWithTag("event_joined_later").performScrollTo().performClick()
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
    }
}
