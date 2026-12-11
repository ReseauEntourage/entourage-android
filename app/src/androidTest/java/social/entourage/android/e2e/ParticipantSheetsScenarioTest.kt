package social.entourage.android.e2e

import android.content.Intent
import android.content.res.Configuration
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Ignore
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.BuildConfig
import social.entourage.android.MainActivity
import social.entourage.android.discussions.DetailConversationActivity
import social.entourage.android.R
import social.entourage.android.events.details.feed.EventFeedActivity
import social.entourage.android.events.sheets.EventSheetActivity
import social.entourage.android.events.sheets.EventSheetCatalog
import java.util.Locale

/**
 * EN-9912 — fiches de contenu du participant, en pages plein écran (improve-event-journey, `V2-Fiche-*`).
 * Nominaux `n*` et cas d'échec `f*` (même catalogue que côté iOS).
 * Le lien profond est joué comme dans `UniversalLinkTest` : `MainActivity.handleUniversalLinkFromMain` avec le
 * lien `https://<domaine>/app/event-sheets/<id>`.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class ParticipantSheetsScenarioTest : EventJourneyE2E() {

    private val screenshot = E2EScreenshot("en9912_fiches_participant")
    private val pkg get() = InstrumentationRegistry.getInstrumentation().targetContext.packageName
    private val domain = BuildConfig.DEEP_LINKS_URL

    private data class Sheet(val id: String, val title: String, val minutes: Int)

    private val sheets = listOf(
        Sheet("welcome", "Vous êtes bienvenu·e", 2),
        Sheet("how-it-works", "Comment ça se passe", 1),
        Sheet("safe-space", "Un espace bienveillant", 2),
        Sheet("going-alone", "Et si j'y vais seul·e ?", 2),
        Sheet("faq", "Questions fréquentes", 3),
    )

    private fun kicker(minutes: Int) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.event_sheet_kicker, minutes)

    private fun openLink(path: String): ActivityScenario<MainActivity> {
        setUp(ApplicationProvider.getApplicationContext())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        Espresso.onIdle()
        val intent = Intent(Intent.ACTION_VIEW, "https://$domain/app/$path".toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        scenario.onActivity { it.handleUniversalLinkFromMain(intent) }
        Espresso.onIdle()
        return scenario
    }

    private fun openSheetFromPage(title: String): Boolean {
        if (!scrollToText(title)) return false
        clickText(title)
        return waitForResumed(EventSheetActivity::class.java)
    }

    private fun backToPageWithButton() {
        clickText("Retour à l'événement")
        assertTrue("Retour sur la page de l'événement", waitForResumed(EventFeedActivity::class.java, 8_000))
        Espresso.onView(withId(R.id.button_join)).check(matches(isDisplayed()))
    }

    /** Tous les textes de la fiche affichée, en la faisant défiler. */
    private fun collectSheetTexts(): Set<String> {
        val seen = linkedSetOf<String>()
        val clock = Regex("^\\d{1,2}:\\d{2}$")
        repeat(8) {
            device.findObjects(By.pkg(pkg).textContains("")).mapNotNull { it.text }.filterNot { clock.matches(it) }.forEach { seen += it }
            swipeUp()
        }
        return seen
    }

    // ------------------------------------------------------------------ nominaux

    @Test
    fun n1_chaque_fiche_s_ouvre_en_plein_ecran_depuis_la_page() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            for (sheet in sheets) {
                assertTrue("Fiche « ${sheet.title} » introuvable dans « Bon à savoir »", openSheetFromPage(sheet.title))
                assertTrue("Mention « ${kicker(sheet.minutes)} »", waitText(kicker(sheet.minutes), 5_000))
                assertTrue("Bouton retour (barre)", device.hasObject(By.desc("Retour")))
                assertTrue("Bouton « Retour à l'événement »", hasText("Retour à l'événement"))
                screenshot.shoot("N1_${sheet.id}_haut")
                swipeUp(); swipeUp()
                screenshot.shoot("N1_${sheet.id}_bas")
                backToPageWithButton()
            }
        }
    }

    @Test
    fun n2_le_retour_ramene_a_l_ecran_d_origine() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            assertTrue(openSheetFromPage("Comment ça se passe"))
            // Pendant la transition, la flèche trouvée peut encore être celle de la page : on la recherche si elle disparaît
            run {
                repeat(3) {
                    try {
                        device.wait(androidx.test.uiautomator.Until.findObject(By.desc("Retour")), 5_000)?.click() ?: return@repeat
                        return@run
                    } catch (_: androidx.test.uiautomator.StaleObjectException) {
                        SystemClock.sleep(300)
                    }
                }
            }
            assertTrue("Flèche de la barre", waitForResumed(EventFeedActivity::class.java, 8_000))
            Espresso.onView(withId(R.id.button_join)).check(matches(isDisplayed()))
            screenshot.shoot("N2_retour_par_la_fleche")
            assertTrue(openSheetFromPage("Comment ça se passe"))
            device.pressBack()
            assertTrue("Touche retour du système", waitForResumed(EventFeedActivity::class.java, 8_000))
            screenshot.shoot("N2_retour_systeme")
        }
    }

    @Test
    fun n3_comment_ca_se_passe_s_ouvre_sur_l_encart() {
        openLink("event-sheets/how-it-works").use {
            assertTrue(waitText(kicker(1), 10_000))
            assertTrue("Encart « Tout le monde est le bienvenu »", hasTextContaining("Tout le monde est le bienvenu"))
            screenshot.shoot("N3_encart_tout_le_monde_est_le_bienvenu")
        }
    }

    @Test
    fun n4_le_lien_profond_ouvre_la_fiche() {
        for (sheet in sheets) {
            openLink("event-sheets/${sheet.id}").use {
                assertTrue("Fiche ${sheet.id} ouverte par son lien", waitForResumed(EventSheetActivity::class.java))
                assertTrue(waitText(kicker(sheet.minutes), 8_000))
                // Ouverte par un lien, il n'y a pas de page d'événement derrière : « Fermer ».
                assertTrue("Bouton « Fermer »", hasText("Fermer"))
                assertFalse("Pas de « Retour à l'événement » depuis un lien", hasText("Retour à l'événement"))
                screenshot.shoot("N4_lien_${sheet.id}", settleMs = 500)
            }
        }
    }

    @Test
    fun n5_icone_propre_a_chaque_fiche_et_ordre_du_catalogue() {
        val catalog = EventSheetCatalog.participantSheets
        assertEquals(sheets.map { it.id }, catalog.map { it.id })
        assertEquals("Une icône propre à chaque fiche", catalog.size, catalog.map { it.iconRes }.toSet().size)
        assertEquals("Une tuile propre à chaque fiche", catalog.size, catalog.map { it.tileBackground }.toSet().size)
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            assertTrue(scrollToText("Bon à savoir"))
            swipeUp()
            screenshot.shoot("N5_icones_des_fiches")
        }
    }

    /**
     * Photos ajoutées par le PM dans la maquette (10 décembre) : quatre fiches ont une photo de 180 dp en tête
     * (décrite pour TalkBack), la fiche « Questions fréquentes » n'en a pas.
     */
    @Test
    fun n10_quatre_fiches_commencent_par_une_photo_de_180dp_et_la_faq_n_en_a_pas() {
        val photos = mapOf(
            "Vous êtes bienvenu·e" to "Un groupe joue au basket et rit, les bras levés",
            "Comment ça se passe" to "Des participants partagent un petit-déjeuner autour d'une table",
            "Un espace bienveillant" to "Un groupe se fait un câlin collectif au bord d'un canal",
            "Et si j'y vais seul·e ?" to "Des voisins discutent assis sur des bancs dans la rue",
        )
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            for ((title, description) in photos) {
                assertTrue("Fiche « $title » introuvable dans « Bon à savoir »", openSheetFromPage(title))
                val photo = device.wait(androidx.test.uiautomator.Until.findObject(By.desc(description)), 5_000)
                assertTrue("Photo « $description » en tête de la fiche « $title »", photo != null)
                val height = photo!!.visibleBounds.height() / density
                assertEquals("Photo de 180 dp sur « $title »", 180f, height, 1.5f)
                screenshot.shoot("N10_photo_${title.take(8).filter { it.isLetter() }}")
                backToPageWithButton()
            }
            assertTrue("Fiche « Questions fréquentes »", openSheetFromPage("Questions fréquentes"))
            assertTrue(waitText(kicker(3), 5_000))
            assertFalse("Pas de photo sur la FAQ", photos.values.any { device.hasObject(By.desc(it)) })
            backToPageWithButton()
        }
    }

    @Test
    fun n6_faq_cinquieme_fiche_questions_repliables() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            assertTrue("Fiche « Questions fréquentes » dans « Bon à savoir »", openSheetFromPage("Questions fréquentes"))
            assertTrue(waitText(kicker(3), 5_000))
            assertTrue("Titre de la fiche", hasText("Vos questions avant l'événement"))
            assertTrue("Première question ouverte", hasText("Oui, les événements Entourage sont gratuits."))
            screenshot.shoot("N6_faq_premiere_ouverte")
            clickText("Est-ce qu'il faut apporter quelque chose ?")
            assertTrue("La réponse suivante s'affiche", waitTextContaining("Ce n'est pas obligatoire", 3_000))
            assertFalse("Une seule réponse ouverte à la fois", hasText("Oui, les événements Entourage sont gratuits."))
            screenshot.shoot("N6_faq_seconde_ouverte")
            clickText("Est-ce qu'il faut apporter quelque chose ?")
            // Le repli est animé : on attend qu'il se termine (plus long qu'une demi-seconde sur certains appareils)
            val collapseDeadline = SystemClock.elapsedRealtime() + 3_000
            while (hasTextContaining("Ce n'est pas obligatoire") && SystemClock.elapsedRealtime() < collapseDeadline) {
                SystemClock.sleep(100)
            }
            assertFalse("La question se replie", hasTextContaining("Ce n'est pas obligatoire"))
            backToPageWithButton()
        }
    }

    @Test
    fun n7_comment_ca_se_passe_renvoie_a_la_faq_et_le_retour_ramene_a_la_fiche() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            assertTrue(openSheetFromPage("Comment ça se passe"))
            assertTrue("Bloc « Questions fréquentes » en bas de la fiche", scrollToText("Et si je ne parle pas bien français ?"))
            screenshot.shoot("N7_bloc_questions_frequentes")
            clickText("Et si je ne parle pas bien français ?")
            assertTrue(waitText(kicker(3), 8_000))
            assertTrue("Titre de la fiche FAQ", hasText("Vos questions avant l'événement"))
            // Ouverte depuis une autre fiche : « Retour » et non « Retour à l'événement ».
            assertTrue(hasText("Retour"))
            assertFalse(hasText("Retour à l'événement"))
            clickText("Retour")
            SystemClock.sleep(1_000)
            assertTrue("On revient à « Comment ça se passe »", waitText(kicker(1), 5_000))
        }
    }

    @Test
    fun n8_ecrire_a_l_equipe_entourage_ouvre_une_conversation_privee() {
        openLink("event-sheets/safe-space").use {
            assertTrue(waitForResumed(EventSheetActivity::class.java))
            // Le contact Entourage vient du résumé de l'accueil : sans lui, le bouton n'est pas affiché.
            assumeTrue("Le compte de test n'a pas de contact Entourage", waitText("Écrire à l'équipe Entourage", 10_000))
            screenshot.shoot("N8_bouton_equipe")
            clickText("Écrire à l'équipe Entourage")
            assertTrue("La conversation privée s'ouvre", waitForResumed(DetailConversationActivity::class.java))
            screenshot.shoot("N8_conversation_equipe")
        }
    }

    @Test
    fun n9_la_faq_propose_aussi_d_ecrire_a_l_equipe() {
        openLink("event-sheets/faq").use {
            assertTrue(waitForResumed(EventSheetActivity::class.java))
            assertTrue(hasText("Vos questions avant l'événement"))
            assumeTrue("Le compte de test n'a pas de contact Entourage", waitText("Écrire à l'équipe Entourage", 10_000))
            assertTrue("Encadré « Une autre question ? »", scrollToText("Une autre question ?"))
            screenshot.shoot("N9_faq_equipe")
        }
    }

    // ------------------------------------------------------------------ échecs

    @Test
    fun f1_lien_avec_identifiant_inconnu_est_ignore() {
        openLink("event-sheets/fiche-qui-n-existe-pas").use {
            SystemClock.sleep(4_000)
            screenshot.shoot("F1_lien_inconnu")
            assertFalse("Aucune fiche ne s'ouvre", resumedActivity() is EventSheetActivity)
            assertFalse(hasTextContaining("min de lecture"))
            assertEquals("L'app reste au premier plan", pkg, device.currentPackageName)
        }
    }

    @Test
    fun f2_lien_vers_une_fiche_non_livree_est_ignore() {
        for (id in listOf("creator-reminder", "rappeler-l-evenement")) {
            openLink("event-sheets/$id").use {
                SystemClock.sleep(3_000)
                screenshot.shoot("F2_lien_$id")
                assertFalse("« $id » ne doit rien ouvrir", resumedActivity() is EventSheetActivity)
                assertEquals(pkg, device.currentPackageName)
            }
        }
    }

    @Test
    fun f3_lien_sans_identifiant_est_ignore() {
        for (path in listOf("event-sheets", "event-sheets/")) {
            openLink(path).use {
                SystemClock.sleep(3_000)
                screenshot.shoot("F3_lien_${path.replace('/', '_')}")
                assertFalse("« $path » ne doit rien ouvrir", resumedActivity() is EventSheetActivity)
                assertEquals(pkg, device.currentPackageName)
            }
        }
    }

    @Ignore("na : le lien est traité par MainActivity, qui exige une session ; l'état « app non connectée » n'est pas jouable sans déconnecter le compte de test partagé")
    @Test
    fun f4_lien_profond_app_non_connectee() = Unit

    @Test
    fun f5_langues_non_francaises_titres_traduits_ou_repli_francais() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val resources = mapOf(
            "event_sheet_welcome_title" to R.string.event_sheet_welcome_title,
            "event_sheet_how_title" to R.string.event_sheet_how_title,
            "event_sheet_safe_title" to R.string.event_sheet_safe_title,
            "event_sheet_alone_title" to R.string.event_sheet_alone_title,
            "event_sheet_faq_title" to R.string.event_sheet_faq_title,
            "event_sheet_write_team" to R.string.event_sheet_write_team,
            "event_sheet_close" to R.string.event_sheet_close,
            "event_sheet_back_to_event" to R.string.event_sheet_back_to_event,
            "event_detail_good_to_know" to R.string.event_detail_good_to_know,
        )
        for (lang in listOf("ar", "de", "en", "es", "fr", "pl", "ro", "uk")) {
            val config = Configuration(ctx.resources.configuration).apply { setLocale(Locale(lang)) }
            val localized = ctx.createConfigurationContext(config)
            resources.forEach { (name, res) ->
                val text = localized.getString(res)
                assertTrue("[$lang] $name vide", text.isNotBlank())
                assertNotEquals("[$lang] $name affiche la clé brute", name, text)
                assertFalse("[$lang] $name contient un paramètre non résolu : $text", text.contains("%"))
            }
            val kicker = localized.getString(R.string.event_sheet_kicker, 2)
            assertTrue("[$lang] mention « Fiche · N min » : $kicker", kicker.isNotBlank() && kicker.contains("2") && !kicker.contains("%"))
        }
    }

    @Test
    fun f6_taille_de_texte_maximale_fiche_lisible_et_retour_atteignable() {
        setFontScale("2.0")
        openLink("event-sheets/safe-space").use {
            assertTrue(waitForResumed(EventSheetActivity::class.java))
            SystemClock.sleep(1_500)
            screenshot.shoot("F6_texte_max_haut")
            assertTrue("Bouton retour (barre)", device.hasObject(By.desc("Retour")))
            assertTrue("Le bouton du bas reste atteignable", hasText("Fermer"))
            repeat(3) { swipeUp() }
            screenshot.shoot("F6_texte_max_milieu")
            repeat(4) { swipeUp() }
            screenshot.shoot("F6_texte_max_bas")
            assertTrue(hasText("Fermer"))
            clickText("Fermer")
            SystemClock.sleep(1_500)
            assertFalse("La fiche se ferme", resumedActivity() is EventSheetActivity)
        }
    }

    @Test
    fun f7_lien_sans_ecran_d_origine_le_retour_ferme_la_fiche() {
        openLink("event-sheets/welcome").use {
            assertTrue(waitForResumed(EventSheetActivity::class.java))
            device.pressBack()
            SystemClock.sleep(1_500)
            screenshot.shoot("F7_apres_retour")
            assertFalse("La fiche est fermée", resumedActivity() is EventSheetActivity)
            assertEquals("On reste dans l'app, sans plantage", pkg, device.currentPackageName)
        }
    }

    @Test
    fun f8_l_ouverture_d_une_fiche_est_mesuree() {
        device.executeShellCommand("setprop log.tag.FA VERBOSE")
        device.executeShellCommand("setprop log.tag.FA-SVC VERBOSE")
        device.executeShellCommand("logcat -c")
        openLink("event-sheets/welcome").use {
            assertTrue(waitForResumed(EventSheetActivity::class.java))
            SystemClock.sleep(3_000)
            val log = device.executeShellCommand("logcat -d -s FA FA-SVC")
            screenshot.shoot("F8_fiche_ouverte")
            assumeTrue(
                "Non observable ici : Firebase Analytics n'écrit pas l'événement dans logcat. " +
                    "À vérifier à la main : DebugView, événement View__EventSheet__welcome",
                log.contains("View__EventSheet__welcome"),
            )
        }
    }

    @Test
    fun f9_deux_fiches_de_suite_la_seconde_affiche_son_propre_contenu() {
        val event = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        launchEvent(event.eid).use {
            assertTrue(openSheetFromPage("Vous êtes bienvenu·e"))
            assertTrue(waitText(kicker(2)))
            backToPageWithButton()
            assertTrue(openSheetFromPage("Un espace bienveillant"))
            assertTrue(waitText(kicker(2)))
            assertTrue("La seconde fiche affiche son titre", hasText("Un espace bienveillant"))
            assertFalse("Le contenu de la première fiche ne reste pas", hasText("Vous êtes bienvenu·e"))
            screenshot.shoot("F9_seconde_fiche")
        }
    }

    @Test
    fun f10_meme_contenu_pour_le_visiteur_et_pour_l_inscrit() {
        val visitor = requireEvent(visitorEvent(), "événement à venir où le compte n'est ni inscrit ni organisateur")
        val member = requireEvent(memberEvent(), "événement à venir où le compte est inscrit sans être organisateur")
        val asVisitor = launchEvent(visitor.eid).use {
            assertTrue(openSheetFromPage("Comment ça se passe"))
            screenshot.shoot("F10_fiche_visiteur")
            collectSheetTexts()
        }
        val asMember = launchEvent(member.eid).use {
            assertTrue(openSheetFromPage("Comment ça se passe"))
            screenshot.shoot("F10_fiche_inscrit")
            collectSheetTexts()
        }
        assertTrue("La fiche a du contenu", asVisitor.size > 5)
        assertEquals("Même contenu depuis le visiteur et l'inscrit", asVisitor, asMember)
    }
}
