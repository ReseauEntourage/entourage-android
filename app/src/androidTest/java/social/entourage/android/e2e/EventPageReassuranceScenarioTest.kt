package social.entourage.android.e2e

import android.content.Intent
import android.os.SystemClock
import android.widget.TextView
import androidx.test.espresso.Espresso
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.matcher.ViewMatchers
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.R
import social.entourage.android.discussions.DetailConversationActivity
import social.entourage.android.events.details.feed.EventFeedActivity
import social.entourage.android.events.sheets.EventSheetActivity
import social.entourage.android.tools.utils.Const

/**
 * EN-9906 — page d'un événement : garantie conviviale, contact avec l'organisateur, « Bon à savoir », partage.
 * Nominaux `n*` et cas d'échec `f*` (même catalogue que côté iOS), sur des événements du staging choisis dynamiquement.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class EventPageReassuranceScenarioTest : EventJourneyE2E() {

    private val screenshot = E2EScreenshot("en9906_page_evenement")

    private val sheetTitles = listOf("Vous êtes bienvenu·e", "Comment ça se passe", "Un espace bienveillant", "Et si j'y vais seul·e ?", "Questions fréquentes")
    private val sheetDurations = listOf("2 min de lecture", "1 min de lecture", "2 min de lecture", "2 min de lecture", "3 min de lecture")

    private val visible = ViewMatchers.Visibility.VISIBLE
    private val gone = ViewMatchers.Visibility.GONE

    private fun conversationIntents(): List<Intent> =
        Intents.getIntents().filter { it.component?.className == DetailConversationActivity::class.java.name }

    // ------------------------------------------------------------------ nominaux

    @Test
    fun n1_visiteur_garantie_bandeau_contact_et_bon_a_savoir() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            screenshot.shoot("N1_haut_de_page")
            visibility(R.id.guarantee_block, visible)
            visibility(R.id.before_block, gone)
            visibility(R.id.good_to_know_block, visible)
            visibility(R.id.tv_write_organizer, visible)
            Espresso.onView(withId(R.id.button_join)).check(matches(withText(R.string.share_and_join_event)))

            assertTrue("Titre « La garantie conviviale »", scrollToText("La garantie conviviale"))
            screenshot.shoot("N1_garantie_conviviale")
            assertTrue("Gratuit", hasTextContaining("Gratuit"))
            assertTrue("Inclusif", hasTextContaining("Inclusif"))
            assertTrue("Rencontres conviviales", hasTextContaining("Rencontres conviviales"))
            // Formulations de la maquette V2-S01-Detail, validées par le PM (écart E2 : on garde la maquette).
            assertTrue("Gratuit · Aucune inscription payante", hasTextContaining("Aucune inscription payante"))
            assertTrue("Inclusif · Tout le monde est bienvenu", hasTextContaining("Tout le monde est bienvenu"))
            assertTrue("Rencontres conviviales · bonne humeur", hasTextContaining("Moment de partage et d'échanges dans la bonne humeur"))
            assertFalse("Pas de formulation « Aucun frais »", hasTextContaining("Aucun frais"))
            assertTrue("Bandeau « Première fois ? »", scrollToText("Première fois ?", contains = true))
            assertTrue("Lien « Comment ça se passe » du bandeau", hasText("Comment ça se passe"))
            assertTrue("Lien « Contacter l'organisateur »", scrollToText("Contacter l'organisateur"))
            screenshot.shoot("N1_contacter_l_organisateur")

            assertTrue("Titre « Bon à savoir »", scrollToText("Bon à savoir"))
            swipeUp()
            screenshot.shoot("N1_bon_a_savoir")
            val tops = sheetTitles.map { title -> requireNotNull(topOf(title)) { "Fiche absente de « Bon à savoir » : $title" } }
            assertEquals("Les fiches sont dans l'ordre attendu : $tops", tops.sorted(), tops)
            sheetDurations.forEach { assertTrue("Durée « $it »", hasText(it)) }
        }
    }

    @Test
    fun n5_bandeau_premiere_fois_sous_les_engagements() {
        // Spec (participation-journey) : « dans ce bloc, sous les engagements, un bandeau « Première fois ? » ».
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            assertTrue(scrollToText("Première fois ?", contains = true))
            // Les engagements sont juste au-dessus du bandeau : selon la hauteur d'écran et la taille de police, on
            // fait défiler d'un petit pas dans le sens qui manque pour les avoir à l'écran tous les deux
            fun commitmentsTop() = device.findObjects(By.textContains("Gratuit")).firstOrNull()?.visibleBounds?.top
            repeat(3) {
                if (topOf("Première fois ?") != null && commitmentsTop() != null) return@repeat
                val x = device.displayWidth / 2
                val (from, to) = if (commitmentsTop() == null) device.displayHeight / 3 to device.displayHeight / 2
                    else device.displayHeight / 2 to device.displayHeight / 3
                device.swipe(x, from, x, to, 20)
                device.waitForIdle()
            }
            val banner = requireNotNull(topOf("Première fois ?")) { "Bandeau « Première fois ? » hors de l'écran" }
            val commitments = requireNotNull(commitmentsTop()) { "Engagements (« Gratuit ») hors de l'écran" }
            screenshot.shoot("N5_position_du_bandeau")
            assertTrue("Le bandeau (y=$banner) doit être sous les engagements (y=$commitments)", banner > commitments)
        }
    }

    @Test
    fun n2_ecrire_et_contacter_ouvrent_la_meme_conversation_privee() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            Espresso.onView(withId(R.id.tv_write_organizer)).check(matches(isDisplayed())).perform(click())
            assertTrue("« Écrire » doit ouvrir une conversation", waitForResumed(DetailConversationActivity::class.java))
            screenshot.shoot("N2_ecrire_ouvre_la_conversation", settleMs = 1_500)
            val viaWrite = conversationIntents().last().getIntExtra(Const.ID, -1)
            assertNotEquals("Identifiant de conversation", -1, viaWrite)
            assertTrue(conversationIntents().last().getBooleanExtra(Const.IS_CONVERSATION_1TO1, false))
            device.pressBack()
            assertTrue(waitForResumed(EventFeedActivity::class.java))
            SystemClock.sleep(1_000)

            assertTrue(scrollToText("Contacter l'organisateur"))
            clickText("Contacter l'organisateur")
            assertTrue("« Contacter l'organisateur » doit ouvrir une conversation", waitForResumed(DetailConversationActivity::class.java))
            screenshot.shoot("N2_contacter_ouvre_la_conversation", settleMs = 1_500)
            val viaContact = conversationIntents().last().getIntExtra(Const.ID, -1)
            assertEquals("Les deux accès ouvrent la même conversation privée", viaWrite, viaContact)
        }
    }

    @Test
    fun n3_partager_dans_l_en_tete_ouvre_la_feuille_de_partage() {
        val event = requireEvent(visitorEvent() ?: memberEvent(), "un événement à venir")
        launchEvent(event.eid).use {
            Espresso.onView(withId(R.id.icon_share)).check(matches(isDisplayed())).perform(click())
            SystemClock.sleep(2_000)
            screenshot.shoot("N3_feuille_de_partage", settleMs = 1_000)
            val chooser = Intents.getIntents().lastOrNull { it.action == Intent.ACTION_CHOOSER }
            assertTrue("La feuille de partage doit s'ouvrir", chooser != null)
            @Suppress("DEPRECATION")
            val sent = chooser!!.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            val text = sent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            assertTrue("Texte d'invitation : $text", text.contains("Cet événement Entourage pourrait vous intéresser."))
            assertTrue("Titre de l'événement : $text", text.contains(event.title.orEmpty()))
            assertTrue("Lien de l'événement : $text", text.contains("/app/outings/"))
            device.pressBack()
        }
    }

    @Test
    fun n4_description_sans_titre_a_savoir() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use { scenario ->
            var description = ""
            scenario.onActivity { description = it.findViewById<TextView>(R.id.event_description)?.text?.toString().orEmpty() }
            assumeTrue("Cet événement n'a pas de description", description.isNotBlank())
            var seenTitle = false
            repeat(8) {
                if (hasText("À savoir")) seenTitle = true
                swipeUp()
            }
            screenshot.shoot("N4_description")
            assertFalse("Le titre « À savoir » ne doit plus s'afficher", seenTitle)
        }
    }

    // ------------------------------------------------------------------ échecs

    @Test
    fun f1_organisateur_ne_voit_aucun_bloc_participant() {
        val event = requireEvent(ownEvent(), "événement organisé par le compte de test")
        launchEvent(event.eid).use {
            visibility(R.id.guarantee_block, gone)
            visibility(R.id.before_block, gone)
            visibility(R.id.good_to_know_block, gone)
            visibility(R.id.tv_write_organizer, gone)
            assertFalse("Pas de « Contacter l'organisateur »", scrollToText("Contacter l'organisateur", maxSwipes = 4))
            assertFalse(hasText("La garantie conviviale"))
            assertFalse(hasText("Bon à savoir"))
            screenshot.shoot("F1_organisateur")
            Espresso.onView(withId(R.id.button_join)).check(matches(withText(R.string.event_cancel_button)))
        }
    }

    @Test
    fun f2_inscrit_sans_garantie_mais_avec_avant_l_evenement_et_le_contact() {
        val event = requireEvent(memberEvent(), "événement à venir où le compte est inscrit sans être organisateur")
        launchEvent(event.eid).use {
            visibility(R.id.guarantee_block, gone)
            visibility(R.id.before_block, visible)
            visibility(R.id.good_to_know_block, visible)
            visibility(R.id.tv_write_organizer, visible)
            Espresso.onView(withId(R.id.button_join)).check(matches(withText(R.string.event_leave_button)))
            assertTrue(scrollToText("Avant l'événement"))
            // Retour d'Alex (10 décembre) : « Contacter l'organisateur » est dans l'encart « Avant l'événement ».
            assertTrue("« Contacter l'organisateur » dans « Avant l'événement »", scrollToText("Contacter l'organisateur"))
            screenshot.shoot("F2_avant_l_evenement")
            assertTrue(hasText("Présentez-vous dans la discussion"))
            assertTrue(hasTextContaining("sera là pour vous accueillir"))
            assertTrue(hasText("Venez comme vous êtes"))
            assertFalse("Pas de garantie conviviale pour un inscrit", hasText("La garantie conviviale"))
            assertTrue(scrollToText("Bon à savoir"))
            screenshot.shoot("F2_bon_a_savoir_inscrit")
        }
    }

    /** Retour d'Alex (10 décembre) : le lien de l'encart « Avant l'événement » ouvre la conversation privée. */
    @Test
    fun n7_contacter_l_organisateur_depuis_avant_l_evenement_ouvre_une_conversation() {
        val event = requireEvent(memberEvent(), "événement à venir où le compte est inscrit sans être organisateur")
        launchEvent(event.eid).use {
            assertTrue(scrollToText("Contacter l'organisateur"))
            clickText("Contacter l'organisateur")
            assertTrue("« Contacter l'organisateur » doit ouvrir une conversation", waitForResumed(DetailConversationActivity::class.java))
            screenshot.shoot("N7_contacter_depuis_avant_l_evenement")
        }
    }

    /** Retour d'Alex (10 décembre) : le bouton flotte sans bandeau blanc, la fin de page passe au-dessus de lui. */
    @Test
    fun n8_le_bouton_du_bas_flotte_et_la_fin_de_page_passe_au_dessus() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            repeat(12) { swipeUp() }
            val button = device.findObject(androidx.test.uiautomator.By.res(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.packageName, "button_join"))
            assertTrue("Bouton du bas affiché", button != null)
            val lastRow = device.findObjects(androidx.test.uiautomator.By.textContains("Questions fréquentes")).maxOfOrNull { it.visibleBounds.bottom }
            assertTrue("Dernière ligne de « Bon à savoir » affichée", lastRow != null)
            assertTrue("La fin de la page passe au-dessus du bouton ($lastRow <= ${button!!.visibleBounds.top})", lastRow!! <= button.visibleBounds.top + 2)
            screenshot.shoot("N8_fin_de_page_au_dessus_du_bouton")
        }
    }

    @Test
    fun f3_conversation_privee_en_erreur_reste_sur_la_page() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            withoutNetwork {
                Espresso.onView(withId(R.id.tv_write_organizer)).perform(click())
                SystemClock.sleep(5_000)
                screenshot.shoot("F3_ecrire_sans_reseau")
                assertTrue("On reste sur la page de l'événement", resumedActivity() is EventFeedActivity)
            }
            Espresso.onView(withId(R.id.event_name)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun f4_sans_organisateur_pas_d_ecrire_ni_contacter() {
        // Le staging ne propose pas d'événement sans organisateur identifié, et l'API n'en crée pas.
        val event = futureEvents().firstOrNull { it.author?.userID == null }
        assumeTrue("Donnée absente sur le staging : événement sans organisateur identifié", event != null)
        launchEvent(event!!.eid).use {
            visibility(R.id.tv_write_organizer, gone)
            assertFalse(hasText("Contacter l'organisateur"))
        }
    }

    @Test
    fun f5_evenement_termine_plus_de_blocs_ni_de_desinscription() {
        // L'API refuse de créer un événement dans le passé (« starts_at must be in the future ») et la liste ne propose que le futur.
        // Les blocs restent jusqu'à la fin du jour de l'événement (EventDetailVisibility) : un événement fini plus tôt
        // dans la journée n'est pas encore « passé »
        val past = futureEvents().firstOrNull {
            val end = it.metadata?.endsAt
            it.member == true && end != null &&
                !social.entourage.android.events.details.EventDetailVisibility.isBeforeEndOfEventDay(end, java.util.Date())
        }
        assumeTrue("Donnée absente sur le staging : événement terminé où le compte est inscrit", past != null)
        launchEvent(past!!.eid).use {
            // Passé : ni « Avant l'événement », ni « Bon à savoir », ni « Quitter l'événement » / « Se désinscrire ».
            visibility(R.id.before_block, gone)
            visibility(R.id.good_to_know_block, gone)
            visibility(R.id.button_join, gone)
            assertFalse("Pas de « Se désinscrire » après l'événement", hasText("Se désinscrire"))
            visibility(R.id.tv_write_organizer, visible)
            screenshot.shoot("F5_evenement_termine")
        }
    }

    @Test
    fun f6_places_limitees_bouton_inchange_sans_mention_de_demande() {
        val event = requireEvent(limitedPlacesEvent(), "événement à places limitées où le compte n'est pas inscrit")
        launchEvent(event.eid).use {
            Espresso.onView(withId(R.id.button_join)).check(matches(withText(R.string.share_and_join_event)))
            repeat(8) {
                assertFalse(hasTextContaining("demande envoyée"))
                swipeUp()
            }
            screenshot.shoot("F6_places_limitees")
        }
    }

    @Test
    fun f7_partager_n_est_plus_dans_le_menu_parametres() {
        val event = requireEvent(memberEvent() ?: visitorEvent(), "un événement à venir")
        launchEvent(event.eid).use {
            Espresso.onView(withId(R.id.icon_settings)).perform(click())
            SystemClock.sleep(1_500)
            screenshot.shoot("F7_menu_parametres", settleMs = 500)
            assertFalse("Pas de « Partager » dans le menu ⚙", hasTextContaining("Partag"))
            device.pressBack()
        }
    }

    @Test
    fun f8_double_appui_sur_une_fiche_une_seule_fiche() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            assertTrue(scrollToText("Un espace bienveillant"))
            val bounds = device.findObject(By.text("Un espace bienveillant")).visibleBounds
            device.click(bounds.centerX(), bounds.centerY())
            device.click(bounds.centerX(), bounds.centerY())
            assertTrue("La fiche doit s'ouvrir", waitForResumed(EventSheetActivity::class.java))
            SystemClock.sleep(1_000)
            screenshot.shoot("F8_apres_double_appui")
            device.pressBack()
            assertTrue("Un seul retour ramène à la page de l'événement", waitForResumed(EventFeedActivity::class.java, 5_000))
            Espresso.onView(withId(R.id.button_join)).check(matches(isDisplayed()))
            screenshot.shoot("F8_apres_un_retour")
        }
    }

    @Test
    fun f9_chargement_en_erreur_pas_de_bloc_fantome() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        withoutNetwork {
            launchEvent(event.eid, awaitName = false).use {
                SystemClock.sleep(5_000)
                screenshot.shoot("F9_page_sans_reseau")
                assertTrue("La page ne plante pas", resumedActivity() is EventFeedActivity)
                visibility(R.id.guarantee_block, gone)
                visibility(R.id.before_block, gone)
                visibility(R.id.good_to_know_block, gone)
                assertFalse(hasText("La garantie conviviale"))
            }
        }
    }

    @Test
    fun f10_faq_cinq_fiches_exactement() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            assertTrue(scrollToText("Bon à savoir"))
            swipeUp()
            screenshot.shoot("F10_cinq_fiches")
            val durations = device.findObjects(By.textContains("min de lecture")).map { it.text }
            assertEquals("Exactement 5 lignes dans « Bon à savoir »", sheetDurations, durations)
            sheetTitles.forEach { assertTrue("Fiche manquante : $it", hasText(it)) }
        }
    }

    @Test
    fun f11_ecran_d_erreur_avec_reessayer_au_chargement() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        withoutNetwork {
            launchEvent(event.eid, awaitName = false).use {
                SystemClock.sleep(5_000)
                screenshot.shoot("F11_erreur_de_chargement")
                visibility(R.id.load_error, visible)
                assertTrue("Bouton « Réessayer »", hasText("Réessayer") || device.hasObject(By.text("Réessayer")))
            }
        }
    }
}
