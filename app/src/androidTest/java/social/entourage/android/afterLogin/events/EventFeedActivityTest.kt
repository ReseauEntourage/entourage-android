package social.entourage.android.afterLogin.events

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.espresso.assertion.ViewAssertions
import androidx.test.espresso.matcher.ViewMatchers
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.EntourageApplication
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.api.model.Events
import social.entourage.android.events.details.feed.EventFeedActivity
import social.entourage.android.tools.utils.Const

@RunWith(AndroidJUnit4::class)
class EventFeedActivityTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("event_details")

    private fun fetchEventIdFromApi(): Int {
        checkUserIsLoggedIn()

        return runBlocking(Dispatchers.IO) {
            val response = EntourageApplication.get().apiModule.eventsRequest
                .getAllEvents(
                    page = 1,
                    per = 10,
                    travelDistance = null,
                    latitude = null,
                    longitude = null,
                    period = "all",
                )
                .execute()

            response.body()?.allEvents?.firstOrNull()?.id
        } ?: throw IllegalStateException("Aucun événement trouvé depuis l'API")
    }

    @Test
    fun test_event_feed_activity_launches() {
        val eventID = fetchEventIdFromApi()

        val intent = Intent(
            ApplicationProvider.getApplicationContext(),
            EventFeedActivity::class.java,
        ).apply {
            putExtra(Const.EVENT_ID, eventID)
        }

        ActivityScenario.launch<EventFeedActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                super.setUp(activity)
            }

            Espresso.onView(ViewMatchers.withId(R.id.event_name))
                .check(ViewAssertions.matches(ViewMatchers.isDisplayed()))
            // « Organisé par , Odile O. » : la virgule de tête ne doit plus apparaître.
            Espresso.onView(
                org.hamcrest.Matchers.allOf(
                    ViewMatchers.withId(R.id.content),
                    ViewMatchers.isDescendantOfA(ViewMatchers.withId(R.id.organizer))
                )
            ).check(ViewAssertions.matches(org.hamcrest.Matchers.not(ViewMatchers.withText(org.hamcrest.Matchers.containsString("par ,")))))
            screenshot.shoot("details d'un event")
        }
    }

    // --- Parcours participant (change improve-event-journey) : blocs de la page selon le rôle ---

    private fun fetchFutureEvents(): List<Events> {
        checkUserIsLoggedIn()
        return runBlocking(Dispatchers.IO) {
            EntourageApplication.get().apiModule.eventsRequest
                .getAllEvents(page = 1, per = 20, travelDistance = null, latitude = null, longitude = null, period = "future")
                .execute().body()?.allEvents.orEmpty()
        }
    }

    /** Ouvre la page de l'événement, attend le nom, puis laisse [check] vérifier les blocs. */
    private fun openEventAndCheck(event: Events, label: String, check: () -> Unit) {
        val intent = Intent(ApplicationProvider.getApplicationContext(), EventFeedActivity::class.java)
            .putExtra(Const.EVENT_ID, event.id)
        ActivityScenario.launch<EventFeedActivity>(intent).use { scenario ->
            scenario.onActivity { activity -> super.setUp(activity) }
            Espresso.onView(ViewMatchers.withId(R.id.event_name))
                .check(ViewAssertions.matches(ViewMatchers.isDisplayed()))
            // Les blocs dépendent du rôle, connu une fois l'événement chargé.
            Thread.sleep(2_000)
            screenshot.shoot(label)
            check()
        }
    }

    private fun visibility(id: Int, expected: ViewMatchers.Visibility) =
        Espresso.onView(ViewMatchers.withId(id))
            .check(ViewAssertions.matches(ViewMatchers.withEffectiveVisibility(expected)))

    @Test
    fun visiteur_voit_garantie_ecrire_et_bon_a_savoir() {
        val me = EntourageApplication.get().me()?.id
        val event = fetchFutureEvents().firstOrNull { it.member != true && it.author?.userID != me }
        assumeTrue("Aucun événement à venir où le compte de test n'est pas inscrit", event != null)
        openEventAndCheck(event!!, "visiteur") {
            visibility(R.id.guarantee_block, ViewMatchers.Visibility.VISIBLE)
            visibility(R.id.good_to_know_block, ViewMatchers.Visibility.VISIBLE)
            visibility(R.id.tv_write_organizer, ViewMatchers.Visibility.VISIBLE)
            Espresso.onView(ViewMatchers.withId(R.id.button_join))
                .check(ViewAssertions.matches(ViewMatchers.withText(R.string.share_and_join_event)))
        }
    }

    @Test
    fun inscrit_voit_ecrire_et_bon_a_savoir_sans_garantie() {
        val me = EntourageApplication.get().me()?.id
        val event = fetchFutureEvents().firstOrNull { it.member == true && it.author?.userID != me }
        assumeTrue("Aucun événement à venir où le compte de test est inscrit sans être organisateur", event != null)
        openEventAndCheck(event!!, "inscrit") {
            visibility(R.id.guarantee_block, ViewMatchers.Visibility.GONE)
            visibility(R.id.good_to_know_block, ViewMatchers.Visibility.VISIBLE)
            visibility(R.id.tv_write_organizer, ViewMatchers.Visibility.VISIBLE)
            Espresso.onView(ViewMatchers.withId(R.id.button_join))
                .check(ViewAssertions.matches(ViewMatchers.withText(R.string.event_leave_button)))
        }
    }

    @Test
    fun fiche_s_ouvre_et_revient_a_l_evenement() {
        val me = EntourageApplication.get().me()?.id
        val event = fetchFutureEvents().firstOrNull { it.author?.userID != me }
        assumeTrue("Aucun événement à venir pour ouvrir une fiche", event != null)
        val intent = Intent(ApplicationProvider.getApplicationContext(), EventFeedActivity::class.java)
            .putExtra(Const.EVENT_ID, event!!.id)
        ActivityScenario.launch<EventFeedActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                super.setUp(activity)
                // Le bloc « Bon à savoir » est dans une île Compose : on ouvre la fiche par le même point d'entrée que ses lignes.
                social.entourage.android.events.sheets.EventSheetActivity.open(activity, "how-it-works")
            }
            val device = androidx.test.uiautomator.UiDevice.getInstance(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation())
            val title = "Comment ça se passe, un événement Entourage ?"
            org.junit.Assert.assertTrue(
                "Fiche non affichée",
                device.wait(androidx.test.uiautomator.Until.hasObject(androidx.test.uiautomator.By.text(title)), 10_000)
            )
            screenshot.shoot("fiche_comment_ca_se_passe")
            device.findObject(androidx.test.uiautomator.By.text("Retour à l'événement")).click()
            Espresso.onView(ViewMatchers.withId(R.id.event_name))
                .check(ViewAssertions.matches(ViewMatchers.isDisplayed()))
            screenshot.shoot("retour_a_l_evenement")
        }
    }

    @Test
    fun organisateur_ne_voit_aucun_bloc_participant() {
        val me = EntourageApplication.get().me()?.id
        val event = fetchFutureEvents().firstOrNull { it.author?.userID == me }
        assumeTrue("Aucun événement à venir organisé par le compte de test", event != null)
        openEventAndCheck(event!!, "organisateur") {
            visibility(R.id.guarantee_block, ViewMatchers.Visibility.GONE)
            visibility(R.id.good_to_know_block, ViewMatchers.Visibility.GONE)
            visibility(R.id.tv_write_organizer, ViewMatchers.Visibility.GONE)
        }
    }
}
