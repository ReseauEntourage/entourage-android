package social.entourage.android.e2e

import android.app.Activity
import android.os.SystemClock
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.EntourageApplication
import social.entourage.android.R
import social.entourage.android.discussions.DetailConversationActivity
import social.entourage.android.events.details.EventGenderWording
import social.entourage.android.events.details.feed.EventFeedActivity
import social.entourage.android.events.joined.EventJoinedActivity
import java.util.Date

/**
 * EN-9903 — écran de confirmation après « Participer » (improve-event-journey, `S02-Inscription`).
 *
 * Nominaux `n*` et cas d'échec `f*` (même catalogue que côté iOS). Les inscriptions réelles se font sur un
 * événement du staging et sont défaites dans `@After` (désinscription + suppression des messages « Unit test … »).
 * Les cas qui n'ont pas besoin de l'inscription lancent l'écran directement sur un événement du compte de test.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class EventJoinedConfirmationScenarioTest : EventJourneyE2E() {

    private val screenshot = E2EScreenshot("en9903_confirmation_inscription")

    @get:Rule
    val composeTestRule = createEmptyComposeRule()

    private val joinedEventIds = mutableListOf<Int>()
    private val postedPrefixes = mutableListOf<Pair<Int, String>>()

    @After
    fun cleanStaging() {
        postedPrefixes.forEach { (id, prefix) -> deleteMyPosts(id, prefix) }
        joinedEventIds.forEach { leaveIfJoined(it) }
    }

    // ------------------------------------------------------------------ outils

    private fun launchJoined(
        eventId: Int,
        title: String = "Unit test café partagé",
        address: String = "12 rue des Lilas, 75011 Paris",
    ): ActivityScenario<EventJoinedActivity> {
        checkUserIsLoggedIn()
        val start = Date(System.currentTimeMillis() + 3 * 24 * 3600 * 1000L)
        val intent = EventJoinedActivity.intent(
            ApplicationProvider.getApplicationContext(),
            eventId = eventId,
            title = title,
            startsAt = start,
            endsAt = Date(start.time + 2 * 3600 * 1000L),
            address = address,
            coverUrl = null,
        )
        val scenario = ActivityScenario.launchActivityForResult<EventJoinedActivity>(intent)
        scenario.onActivity { activity -> super.setUp(activity) }
        composeTestRule.waitUntil(15_000) { composeTestRule.onAllNodesWithTag("event_joined_title").fetchSemanticsNodes().isNotEmpty() }
        return scenario
    }

    private fun waitFor(tag: String, ms: Long = 20_000) =
        composeTestRule.waitUntil(ms) { composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    private fun typeMessage(text: String) {
        composeTestRule.onNodeWithTag("event_joined_message").performScrollTo().performTextReplacement(text)
    }

    private fun send() {
        composeTestRule.onNodeWithTag("event_joined_send").performScrollTo().performClick()
    }

    private fun awaitFinished(scenario: ActivityScenario<*>, ms: Long = 20_000): Boolean {
        val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) {
            if (scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED) return true
            SystemClock.sleep(300)
        }
        return false
    }

    /** Joue le vrai parcours : page de l'événement, appui sur « Participer », attente de l'écran de confirmation. */
    private fun joinForReal(eventId: Int): ActivityScenario<EventFeedActivity> {
        leaveIfJoined(eventId)
        joinedEventIds += eventId
        val scenario = launchEvent(eventId)
        Espresso.onView(withId(R.id.button_join)).check(matches(withText(R.string.share_and_join_event)))
        Espresso.onView(withId(R.id.button_join)).perform(click())
        // Les événements « Entourage » demandent d'abord le rôle : animateur ou participant (parcours existant, hors périmètre).
        if (device.wait(androidx.test.uiautomator.Until.hasObject(androidx.test.uiautomator.By.text("Participant")), 3_000)) {
            device.findObject(androidx.test.uiautomator.By.text("Participant")).click()
        }
        try {
            waitFor("event_joined_title")
        } catch (e: Throwable) {
            screenshot.shoot("DEBUG_apres_participer_${eventId}", settleMs = 500)
            throw AssertionError("Pas d'écran de confirmation après « Participer » (événement $eventId, membre côté serveur : ${isMemberNow(eventId)}, activité : ${resumedActivity()?.javaClass?.simpleName})", e)
        }
        return scenario
    }

    private fun expectedTitle(gender: String?) = when (gender) {
        "female" -> "Vous êtes inscrite !"
        "male" -> "Vous êtes inscrit !"
        else -> "Vous êtes inscrit(e) !"
    }

    private inline fun withUser(gender: String? = KEEP, firstName: String? = KEEP, block: () -> Unit) {
        val app = EntourageApplication.get()
        val me = app.me()!!
        val oldGender = me.gender
        val oldName = me.firstName
        try {
            if (gender !== KEEP) me.gender = gender
            if (firstName !== KEEP) me.firstName = firstName
            app.saveUser(me)
            block()
        } finally {
            me.gender = oldGender
            me.firstName = oldName
            app.saveUser(me)
        }
    }

    // ------------------------------------------------------------------ nominaux

    @Test
    fun n1_ecran_complet_apres_participer() {
        val event = requireEvent(joinableEvent(), "événement à venir sans limite de places où le compte n'est pas inscrit")
        joinForReal(event.eid).use {
            val me = EntourageApplication.get().me()
            screenshot.shoot("N1_ecran_de_confirmation", settleMs = 1_500)
            composeTestRule.onNodeWithTag("event_joined_title").assertIsDisplayed()
                .assertTextContains(expectedTitle(me?.gender))
            composeTestRule.onNodeWithText("Les autres participants seront heureux de vous rencontrer. Venez comme vous êtes !", substring = true).assertExists()
            composeTestRule.onNode(hasText(event.title ?: "", substring = true)).assertExists()
            event.metadata?.displayAddress?.takeIf { it.isNotBlank() && event.online != true }?.let {
                composeTestRule.onNode(hasText(it.take(12), substring = true)).assertExists()
            }
            composeTestRule.onNodeWithTag("event_joined_calendar").assertExists()
            val firstName = me?.firstName?.trim().orEmpty()
            composeTestRule.onNodeWithTag("event_joined_message").performScrollTo()
                .assertTextContains("Bonjour à tous ! Je m'appelle $firstName et j'ai hâte de vous rencontrer !", substring = true)
            composeTestRule.onNodeWithTag("event_joined_send").assertIsEnabled()
            composeTestRule.onNodeWithTag("event_joined_later").assertExists()
            screenshot.shoot("N1_champ_et_boutons")
            composeTestRule.onNodeWithTag("event_joined_later").performScrollTo().performClick()
            Espresso.onView(withId(R.id.button_join)).check(matches(withText(R.string.event_leave_button)))
            screenshot.shoot("N1_retour_page_inscrit", settleMs = 800)
        }
    }

    @Test
    fun n2_envoyer_publie_le_message_et_ouvre_la_conversation() {
        val event = requireEvent(joinableEvent(), "événement à venir sans limite de places où le compte n'est pas inscrit")
        val text = "Unit test bienvenue ${System.currentTimeMillis()}"
        postedPrefixes += event.eid to text
        joinForReal(event.eid).use {
            typeMessage(text)
            screenshot.shoot("N2_message_saisi")
            send()
            assertTrue("La conversation de l'événement doit s'ouvrir", waitForResumed(DetailConversationActivity::class.java))
            screenshot.shoot("N2_conversation_ouverte", settleMs = 1_500)
            assertEquals("Le message est publié une seule fois dans l'événement", 1, myPosts(event.eid, text).size)
        }
    }

    @Test
    fun n3_titre_accorde_au_genre() {
        // Au niveau ressources : les trois formes existent et diffèrent.
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val fr = ctx.createConfigurationContext(android.content.res.Configuration(ctx.resources.configuration).apply { setLocale(java.util.Locale.FRENCH) })
        fun title(g: String?) = fr.getString(EventGenderWording.joinedTitleRes(g))
        assertEquals("Vous êtes inscrite !", title("female"))
        assertEquals("Vous êtes inscrit !", title("male"))
        assertEquals("Vous êtes inscrit(e) !", title(null))
        // Au niveau écran : on change le genre du profil local (restauré ensuite) et on lit le titre affiché.
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        for (g in listOf("female", "male", null)) {
            withUser(gender = g) {
                launchJoined(own.eid).use {
                    composeTestRule.onNodeWithTag("event_joined_title").assertTextContains(expectedTitle(g))
                    screenshot.shoot("N3_titre_${g ?: "neutre"}")
                }
            }
        }
    }

    // ------------------------------------------------------------------ échecs

    @Test
    fun f1_inscription_refusee_sans_reseau() {
        val event = requireEvent(joinableEvent(), "événement à venir sans limite de places où le compte n'est pas inscrit")
        leaveIfJoined(event.eid)
        joinedEventIds += event.eid
        launchEvent(event.eid).use {
            withoutNetwork {
                Espresso.onView(withId(R.id.button_join)).perform(click())
                // Compte animateur : l'app demande d'abord le rôle ; on répond « Participant » pour que l'inscription soit tentée.
                if (device.wait(androidx.test.uiautomator.Until.hasObject(androidx.test.uiautomator.By.text("Participant")), 3_000)) {
                    device.findObject(androidx.test.uiautomator.By.text("Participant")).click()
                }
                SystemClock.sleep(6_000)
                screenshot.shoot("F1_inscription_sans_reseau")
                assertEquals(
                    "Pas d'écran de confirmation quand l'inscription échoue",
                    0, composeTestRule.onAllNodesWithTag("event_joined_title").fetchSemanticsNodes().size,
                )
                assertFalse(resumedActivity() is EventJoinedActivity)
                assertTrue("Le bouton « Participer » reste proposé", hasText("Participer et rejoindre la discussion"))
            }
            assertFalse("Aucune inscription ne doit exister côté serveur", isMemberNow(event.eid))
        }
    }

    @Test
    fun f2_message_vide_bouton_inactif() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        launchJoined(own.eid).use {
            typeMessage("")
            composeTestRule.onNodeWithTag("event_joined_send").performScrollTo().assertIsNotEnabled()
            screenshot.shoot("F2_champ_vide")
        }
    }

    @Test
    fun f3_message_d_espaces_bouton_inactif() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        launchJoined(own.eid).use {
            typeMessage("    ")
            composeTestRule.onNodeWithTag("event_joined_send").performScrollTo().assertIsNotEnabled()
            screenshot.shoot("F3_espaces_seulement")
        }
    }

    @Test
    fun f4_envoi_en_erreur_texte_conserve() {
        // Événement inexistant : le serveur répond 404, rien n'est publié nulle part.
        launchJoined(2_000_000_000).use { scenario ->
            val text = "Unit test erreur ${System.currentTimeMillis()}"
            typeMessage(text)
            send()
            waitFor("event_joined_error")
            composeTestRule.onNodeWithTag("event_joined_error").assertExists()
            composeTestRule.onNodeWithTag("event_joined_message").performScrollTo().assertTextContains(text)
            composeTestRule.onNodeWithTag("event_joined_title").assertExists()
            assertNotEquals("L'écran reste ouvert", androidx.lifecycle.Lifecycle.State.DESTROYED, scenario.state)
            screenshot.shoot("F4_erreur_d_envoi")
        }
    }

    @Test
    fun f5_double_appui_une_seule_publication() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        val text = "Unit test double ${System.currentTimeMillis()}"
        postedPrefixes += own.eid to text
        launchJoined(own.eid).use { scenario ->
            typeMessage(text)
            composeTestRule.onNodeWithTag("event_joined_send").performScrollTo()
            composeTestRule.onNodeWithTag("event_joined_send").performClick()
            // L'écran se ferme dès le premier appui réussi : le second peut déjà viser un écran disparu.
            runCatching { composeTestRule.onNodeWithTag("event_joined_send").performClick() }
            screenshot.shoot("F5_deux_appuis")
            awaitFinished(scenario)
            SystemClock.sleep(1_500)
            assertEquals("Un seul message publié malgré le double appui", 1, myPosts(own.eid, text).size)
        }
    }

    @Test
    fun f6_plus_tard_ne_publie_rien() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        val before = myPosts(own.eid, "Bonjour à tous").size
        launchJoined(own.eid).use { scenario ->
            composeTestRule.onNodeWithTag("event_joined_later").performScrollTo().performClick()
            assertTrue(awaitFinished(scenario))
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
        SystemClock.sleep(1_000)
        assertEquals("Rien n'est publié avec « Plus tard »", before, myPosts(own.eid, "Bonjour à tous").size)
    }

    @Test
    fun f7_croix_ne_publie_rien() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        val before = myPosts(own.eid, "Bonjour à tous").size
        launchJoined(own.eid).use { scenario ->
            composeTestRule.onNodeWithTag("event_joined_close").performClick()
            assertTrue(awaitFinished(scenario))
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
        SystemClock.sleep(1_000)
        assertEquals("Rien n'est publié avec la croix", before, myPosts(own.eid, "Bonjour à tous").size)
    }

    @Test
    fun f8_tres_long_message_emoji_retours_a_la_ligne() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        val stamp = System.currentTimeMillis()
        val prefix = "Unit test long $stamp"
        postedPrefixes += own.eid to prefix
        val text = "$prefix 😀🎉\nDeuxième ligne\n\n" + "Ligne de test très longue avec accents éàç et œ. ".repeat(42)
        assertTrue(text.length > 2_000)
        launchJoined(own.eid).use { scenario ->
            typeMessage(text)
            composeTestRule.onNodeWithTag("event_joined_send").performScrollTo().assertIsEnabled()
            screenshot.shoot("F8_message_long")
            send()
            // Soit la publication aboutit (écran fermé), soit une erreur propre s'affiche : jamais de plantage.
            val end = SystemClock.elapsedRealtime() + 20_000
            var outcome = "rien"
            while (SystemClock.elapsedRealtime() < end && outcome == "rien") {
                if (scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED) outcome = "publié"
                else if (runCatching { composeTestRule.onAllNodesWithTag("event_joined_error").fetchSemanticsNodes().isNotEmpty() }
                        .getOrElse { outcome = "publié"; false }
                ) outcome = "erreur"
                else SystemClock.sleep(300)
            }
            assertNotEquals("Ni publication ni erreur au bout de 20 s", "rien", outcome)
            if (outcome == "erreur") screenshot.shoot("F8_erreur_propre")
        }
    }

    @Test
    fun f9_prenom_absent_pas_de_phrase_tronquee() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        withUser(firstName = "") {
            launchJoined(own.eid).use {
                val field = composeTestRule.onNodeWithTag("event_joined_message").performScrollTo()
                field.assertTextContains("Bonjour à tous ! J'ai hâte de vous rencontrer !")
                composeTestRule.onAllNodes(hasText("Je m'appelle", substring = true)).assertCountEquals(0)
                composeTestRule.onAllNodes(hasText("  ", substring = true)).assertCountEquals(0)
                composeTestRule.onAllNodes(hasText(", !", substring = true)).assertCountEquals(0)
                screenshot.shoot("F9_sans_prenom")
            }
        }
    }

    @Test
    fun f10_places_limitees_meme_ecran_sans_demande() {
        val event = requireEvent(limitedPlacesEvent(), "événement à places limitées où le compte n'est pas inscrit")
        leaveIfJoined(event.eid)
        joinedEventIds += event.eid
        launchEvent(event.eid).use {
            Espresso.onView(withId(R.id.button_join)).perform(click())
            // Modale « Places limitées » (textes validés par le PM, sans notion de demande), puis confirmation.
            val cta = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.event_limited_places_cta_primary)
            assertEquals("Je m’inscris", cta)
            assertTrue("Bouton de la modale introuvable", waitText(cta))
            screenshot.shoot("F10_modale_places_limitees")
            assertTrue("Titre « Places limitées »", hasText("Places limitées"))
            assertTrue("Texte de la modale", hasTextContaining("Le nombre de places est limité. En vous inscrivant, vous rejoignez la discussion"))
            assertTrue("Rappel de désinscription", hasTextContaining("Pensez à vous désinscrire pour laisser votre place."))
            assertFalse("Plus de « Demander ma place »", hasText("Demander ma place"))
            assertFalse("Plus de « Réservez votre place ! »", hasText("Réservez votre place !"))
            assertFalse("Plus d'étapes « sur demande »", hasTextContaining("sur demande"))
            clickText(cta)
            waitFor("event_joined_title")
            screenshot.shoot("F10_ecran_de_confirmation")
            composeTestRule.onAllNodes(hasText("demande", substring = true, ignoreCase = true)).assertCountEquals(0)
            composeTestRule.onAllNodes(hasText("transmise", substring = true, ignoreCase = true)).assertCountEquals(0)
            composeTestRule.onNodeWithTag("event_joined_title").assertTextContains(expectedTitle(EntourageApplication.get().me()?.gender))
        }
    }

    // ------------------------------------------------------------------ bonus Android

    @Test
    fun b1_rotation_conserve_le_texte_saisi() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        launchJoined(own.eid).use {
            val text = "Unit test rotation ${System.currentTimeMillis()}"
            typeMessage(text)
            device.setOrientationLeft()
            SystemClock.sleep(2_000)
            screenshot.shoot("B1_paysage")
            composeTestRule.waitUntil(10_000) { composeTestRule.onAllNodesWithTag("event_joined_message").fetchSemanticsNodes().isNotEmpty() }
            composeTestRule.onNodeWithTag("event_joined_message").performScrollTo().assertTextContains(text)
            device.setOrientationNatural()
        }
    }

    @Test
    fun b2_bouton_calendrier_ne_plante_pas() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        launchJoined(own.eid).use {
            composeTestRule.onNodeWithTag("event_joined_calendar").performClick()
            SystemClock.sleep(2_000)
            screenshot.shoot("B2_apres_calendrier")
            val pkg = InstrumentationRegistry.getInstrumentation().targetContext.packageName
            repeat(4) {
                if (device.currentPackageName != pkg) { device.pressBack(); SystemClock.sleep(1_500) }
            }
            assertTrue("L'application est toujours là", waitForResumed(EventJoinedActivity::class.java))
        }
    }

    @Test
    fun b3_touche_retour_vaut_plus_tard() {
        val own = requireEvent(ownEvent(), "événement organisé par le compte de test")
        launchJoined(own.eid).use { scenario ->
            device.pressBack()
            assertTrue(awaitFinished(scenario))
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
    }

    private companion object {
        /** Valeur sentinelle « ne pas toucher » pour [withUser] (comparée par identité). */
        @Suppress("StringShouldBeRawString")
        val KEEP: String = String(charArrayOf('\u0000', 'k', 'e', 'e', 'p'))
    }
}
