package social.entourage.android.e2e

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.test.espresso.Espresso.onIdle
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasComponent
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isSelected
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import social.entourage.android.grantPermissionsRule
import org.junit.rules.TestRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.CoreMatchers.containsString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import social.entourage.android.EntourageApplication
import social.entourage.android.MainActivity
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.api.model.Summary
import social.entourage.android.events.list.WelcomeEventsListActivity
import social.entourage.android.home.HomeComposeFragment
import social.entourage.android.home.NationalGroupsActivity
import social.entourage.android.home.WelcomeJourneyApi
import social.entourage.android.home.WelcomeJourneyCongrat
import social.entourage.android.home.WelcomeJourneyStep
import social.entourage.android.home.compose.JOURNEY_CAROUSEL_TAG

/**
 * Scénario E2E "connecté" : parcours de bienvenue facultatif de la home Compose (EN-9653).
 *
 * Le summary est simulé (`HomeComposeFragment.summaryEventsOverride`) et l'appel réseau
 * POST users/onboarding_step_skipped est intercepté (`WelcomeJourneyApi.skipHandler`) :
 * rien n'est modifié sur le compte de test côté serveur. On vérifie que
 *  - aucune étape n'est verrouillée,
 *  - chaque bouton / lien envoie vers le bon écran,
 *  - chaque "Passer" envoie le bon argument et passe l'étape en "Passée",
 *  - le menu "Masquer le parcours" demande confirmation puis masque le parcours,
 *  - le tableau de debug (clic sur le logo) se met à jour à chaque clic.
 *
 * La carte du parcours est un seul item de la liste Compose de la home : les nœuds sont ciblés par
 * leur texte / contentDescription et amenés à l'écran avec `performScrollTo`.
 * Seule l'étape 1 a un effet de bord réel : ouvrir la vidéo appelle `resources/welcome`
 * côté serveur (comportement existant, hors périmètre de ce test).
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class WelcomeJourneyScenarioTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("parcours_bienvenue")
    private val device: UiDevice by lazy {
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    private val permissionRule: TestRule = grantPermissionsRule(
        Manifest.permission.POST_NOTIFICATIONS
    )
    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain
        .outerRule(permissionRule)
        .around(composeRule)

    private val originalSkipHandler = WelcomeJourneyApi.skipHandler
    private val originalHideHandler = WelcomeJourneyApi.hideHandler
    private val skipRequests = mutableListOf<String>()
    private var hideRequests = 0

    /** L'app s'affiche toujours en français (langue choisie dans l'app) : les libellés se lisent en français quelle que soit la langue de l'appareil. */
    private fun string(id: Int): String {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val fr = base.createConfigurationContext(
            android.content.res.Configuration(base.resources.configuration).apply { setLocale(java.util.Locale.FRENCH) }
        )
        return fr.getString(id)
    }

    @Before
    fun setUp() {
        checkUserIsLoggedIn()
        composeRule.activityRule.scenario.onActivity { activity ->
            super.setUp(activity)
        }
        skipRequests.clear()
        hideRequests = 0
        // POST users/onboarding_journey_hidden est intercepté : pas de masquage réel du compte de test
        WelcomeJourneyApi.hideHandler = { onResult ->
            hideRequests++
            onResult(true)
        }
        WelcomeJourneyApi.skipHandler = { step, onResult ->
            skipRequests += step.apiStep
            onResult(true)
        }
        clearHiddenFlag()
        checkNoPopUpOnHome()
        onIdle()
    }

    @After
    override fun tearDown() {
        WelcomeJourneyApi.skipHandler = originalSkipHandler
        WelcomeJourneyApi.hideHandler = originalHideHandler
        HomeComposeFragment.summaryEventsOverride = null
        clearHiddenFlag()
        super.tearDown()
    }

    // ---------------------------------------------------------------- scénarios

    @Test
    fun aucuneEtapeVerrouilleeEtBoutonsAmenentAuBonEcran() {
        showJourney(emptyList())
        screenshot.shoot("parcours_vierge")

        // Carrousel : les 4 cartes existent, on les fait défiler une à une. Aucune étape verrouillée : les 4
        // boutons et liens "Passer" sont actifs dès le premier affichage.
        WelcomeJourneyStep.entries.forEach { step ->
            reveal(step)
            skipNode(step).assertIsDisplayed()
            buttonNode(step).assertIsDisplayed().assertIsEnabled()
            screenshot.shoot("carrousel_etape_${step.index}")
        }

        stubDestinations()

        reveal(WelcomeJourneyStep.WEBINAR)
        buttonNode(WelcomeJourneyStep.WEBINAR).performClick()
        intended(
            allOf(
                hasComponent(WelcomeEventsListActivity::class.java.name),
                hasExtra("TYPE", "welcome")
            )
        )

        reveal(WelcomeJourneyStep.NATIONAL_GROUP)
        buttonNode(WelcomeJourneyStep.NATIONAL_GROUP).performClick()
        intended(hasComponent(NationalGroupsActivity::class.java.name))
        screenshot.shoot("destinations_verifiees")

        // Étape 1 : ouvre la vidéo de bienvenue (bottom sheet)
        reveal(WelcomeJourneyStep.VIDEO)
        buttonNode(WelcomeJourneyStep.VIDEO).performClick()
        assertTrue(
            "La vidéo de bienvenue ne s'est pas ouverte",
            device.wait(Until.hasObject(By.res(packageName(), "webview_video")), 10_000)
        )
        screenshot.shoot("video_bienvenue")
        device.pressBack()

        // Étape 4 « premier événement » : page événements classique (onglet Événements), sans filtre
        reveal(WelcomeJourneyStep.PAPOTAGES)
        buttonNode(WelcomeJourneyStep.PAPOTAGES).performClick()
        onView(withId(R.id.navigation_events)).check(matches(isSelected()))
    }

    @Test
    fun passerChaqueEtapeEnvoieLeBonArgumentEtPasseLEtape() {
        showJourney(emptyList())

        WelcomeJourneyStep.entries.forEach { step ->
            reveal(step)
            skipNode(step).performClick()
            composeRule.waitForIdle()

            // L'étape passe en "Passée" avec le lien "Découvrir cette étape", sans bouton ni "Passer"
            redoNode(step).assertExists()
            skipNode(step).assertDoesNotExist()
            buttonNode(step).assertDoesNotExist()
            screenshot.shoot("etape_${step.index}_passee")
        }

        assertEquals(
            "Arguments envoyés à POST users/onboarding_step_skipped",
            listOf("welcome_watched", "neighborhood_national", "webinar_or_first_steps", "papotages"),
            skipRequests
        )
        // Tout est passé : les 4 étapes sont "Passées", aucune n'est comptée comme faite
        scrollToJourneyTop()
        // Le carrousel ne compose que les cartes proches de l'écran : on les passe en revue une à une
        WelcomeJourneyStep.entries.forEach { step ->
            reveal(step)
            composeRule.onNode(
                hasText(STEP_TITLES[step.index - 1]) and hasText(string(R.string.welcome_journey_badge_skipped))
            ).assertExists()
        }
        composeRule.onNodeWithContentDescription("0 étape faite sur 4").assertExists()
        reveal(WelcomeJourneyStep.VIDEO)
        screenshot.shoot("tout_passe")
    }

    @Test
    fun etapeFaiteEtEtapePasseeSontAfficheesSelonLeSummary() {
        showJourney(
            listOf(
                WelcomeJourneyStep.VIDEO.doneEvent,
                WelcomeJourneyStep.NATIONAL_GROUP.skippedEvent
            )
        )
        screenshot.shoot("une_faite_une_passee")

        scrollToJourneyTop()
        composeRule.onNodeWithContentDescription("1 étape faite sur 4").assertExists()
        reveal(WelcomeJourneyStep.VIDEO)
        composeRule.onNode(hasText(STEP_TITLES[0]) and hasText("Terminé")).assertExists()
        // Étape vidéo terminée : plus aucun bouton, ni « Regarder la vidéo » ni « Revoir la vidéo », ni « Passer »
        buttonNode(WelcomeJourneyStep.VIDEO).assertDoesNotExist()
        composeRule.onNodeWithText("Revoir la vidéo").assertDoesNotExist()
        skipNode(WelcomeJourneyStep.VIDEO).assertDoesNotExist()
        reveal(WelcomeJourneyStep.NATIONAL_GROUP)
        composeRule.onNode(hasText(STEP_TITLES[1]) and hasText(string(R.string.welcome_journey_badge_skipped)))
            .assertExists()
        redoNode(WelcomeJourneyStep.NATIONAL_GROUP).assertIsDisplayed()
        // Les étapes restantes restent actives et passables
        reveal(WelcomeJourneyStep.WEBINAR)
        skipNode(WelcomeJourneyStep.WEBINAR).assertIsDisplayed()
        buttonNode(WelcomeJourneyStep.WEBINAR).assertIsDisplayed().assertIsEnabled()
        reveal(WelcomeJourneyStep.PAPOTAGES)
        skipNode(WelcomeJourneyStep.PAPOTAGES).assertIsDisplayed()
        buttonNode(WelcomeJourneyStep.PAPOTAGES).assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun compteurVisibleEtNumerosDEtapeSurLesQuatreCartes() {
        // 0, 1 puis 2 étapes faites : le compteur visible suit les capsules, au singulier pour 0 et 1
        val doneEvents = WelcomeJourneyStep.entries.map { it.doneEvent }
        listOf(
            emptyList<String>() to "0 étape faite sur 4",
            doneEvents.take(1) to "1 étape faite sur 4",
            doneEvents.take(2) to "2 étapes faites sur 4",
        ).forEach { (events, expected) ->
            showJourney(events)
            composeRule.onNode(hasText(expected), useUnmergedTree = true).assertIsDisplayed()
            screenshot.shoot("compteur_${expected.substringBefore(' ')}_faites")
        }

        // « Étape N » sur les 4 cartes, y compris terminée et passée
        showJourney(listOf(WelcomeJourneyStep.VIDEO.doneEvent, WelcomeJourneyStep.NATIONAL_GROUP.skippedEvent))
        WelcomeJourneyStep.entries.forEach { step ->
            reveal(step)
            composeRule.onNode(hasText("Étape ${step.index}"), useUnmergedTree = true).assertIsDisplayed()
        }
        reveal(WelcomeJourneyStep.NATIONAL_GROUP)
        screenshot.shoot("numero_etape_passee")
    }

    @Test
    fun derniereEtapeFaiteNAffichePlusDeBouton() {
        showJourney(listOf(WelcomeJourneyStep.PAPOTAGES.doneEvent))
        screenshot.shoot("derniere_etape_faite")

        reveal(WelcomeJourneyStep.PAPOTAGES)
        composeRule.onNode(hasText(STEP_TITLES[3]) and hasText("Terminé")).assertExists()
        buttonNode(WelcomeJourneyStep.PAPOTAGES).assertDoesNotExist()
        skipNode(WelcomeJourneyStep.PAPOTAGES).assertDoesNotExist()
    }

    @Test
    fun decouvrirUneEtapePasseeOuvreLeBonEcran() {
        showJourney(
            listOf(
                WelcomeJourneyStep.NATIONAL_GROUP.skippedEvent,
                WelcomeJourneyStep.WEBINAR.skippedEvent
            )
        )
        stubDestinations()

        reveal(WelcomeJourneyStep.WEBINAR)
        redoNode(WelcomeJourneyStep.WEBINAR).performClick()
        intended(
            allOf(
                hasComponent(WelcomeEventsListActivity::class.java.name),
                hasExtra("TYPE", "welcome")
            )
        )

        reveal(WelcomeJourneyStep.NATIONAL_GROUP)
        redoNode(WelcomeJourneyStep.NATIONAL_GROUP).performClick()
        intended(hasComponent(NationalGroupsActivity::class.java.name))
    }

    /**
     * EN-9938 : le parcours ne masque plus la suggestion. Le moteur du compte de staging peut ne rien proposer
     * (et le back ne renvoie pas encore de prochain pas pendant le parcours) : le test s'ignore alors proprement.
     * Ce même ordre est vérifié de façon déterministe dans `HomeRefonteComposeTest`.
     */
    @Test
    fun parcoursEtSuggestionSontAffichesEnsembleQuandLeMoteurEnPropose() {
        showJourney(emptyList())
        var visible = false
        val start = System.currentTimeMillis()
        while (!visible && System.currentTimeMillis() - start < 20_000) {
            composeRule.activityRule.scenario.onActivity { activity ->
                val home = findHomeFragment(activity.supportFragmentManager) ?: return@onActivity
                val section = HomeComposeFragment::class.java.getDeclaredField("suggestionSection")
                    .apply { isAccessible = true }.get(home) as? social.entourage.android.suggestion.HomeSuggestionSlots
                visible = section != null && (section.heroVisibleInCompose || section.explorerVisibleInCompose)
            }
            if (!visible) Thread.sleep(500)
        }
        org.junit.Assume.assumeTrue("Le moteur de suggestions ne propose rien à ce compte de test", visible)
        composeRule.waitForIdle()
        scrollToJourneyTop()
        composeRule.onNodeWithText(JOURNEY_TITLE).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.welcome_journey_subtitle_start)).assertIsDisplayed()
        screenshot.shoot("parcours_et_suggestion")
        val suggestionTitle = listOf(R.string.home_suggestion_hero_title, R.string.home_suggestion_explorer_title)
            .map { string(it) }
            .first { composeRule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        val journeyBottom = composeRule.onNodeWithText(string(R.string.welcome_journey_subtitle_start))
            .fetchSemanticsNode().boundsInRoot.bottom
        val suggestionTop = composeRule.onNodeWithText(suggestionTitle).fetchSemanticsNode().boundsInRoot.top
        assertTrue("La suggestion est sous le parcours", suggestionTop >= journeyBottom)
    }

    @Test
    fun menuMasquerLeParcoursDemandeConfirmation() {
        showJourney(emptyList())
        scrollToJourneyTop()
        val options = string(R.string.welcome_journey_options)

        // Annuler : le parcours reste affiché
        composeRule.onNodeWithContentDescription(options).performClick()
        composeRule.onNodeWithText(string(R.string.welcome_journey_hide_menu)).assertIsDisplayed()
        screenshot.shoot("menu_options")
        composeRule.onNodeWithText(string(R.string.welcome_journey_hide_menu)).performClick()

        onView(withText(R.string.welcome_journey_hide_title)).check(matches(isDisplayed()))
        screenshot.shoot("confirmation_masquer")
        onView(withId(R.id.btn_hide_cancel)).perform(click())
        onView(withText(R.string.welcome_journey_hide_title)).check(doesNotExist())
        composeRule.onNodeWithContentDescription(options).assertIsDisplayed()

        // Confirmer : le parcours disparaît
        composeRule.onNodeWithContentDescription(options).performClick()
        composeRule.onNodeWithText(string(R.string.welcome_journey_hide_menu)).performClick()
        onView(withId(R.id.btn_hide_confirm)).perform(click())
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription(options).assertCountEquals(0)
        assertEquals("Appels à POST users/onboarding_journey_hidden", 1, hideRequests)
        screenshot.shoot("parcours_masque")
    }

    @Test
    fun tableauDeDebugSeMetAJourACadaClic() {
        showJourney(emptyList(), keepDebugPanel = true)
        assertTrue(
            "Le tableau de debug n'apparaît pas après l'clic sur le logo",
            device.wait(Until.hasObject(By.textContains("DEBUG parcours de bienvenue")), 5_000)
        )
        onView(withText(containsString("1 Vidéo"))).check(matches(withText(containsString("TODO"))))

        reveal(WelcomeJourneyStep.NATIONAL_GROUP)
        skipNode(WelcomeJourneyStep.NATIONAL_GROUP).performClick()
        composeRule.waitForIdle()
        onView(withText(containsString("Dernière action : Passer étape 2"))).check(matches(isDisplayed()))
        onView(withText(containsString("2 Groupe national"))).check(matches(withText(containsString("SKIPPED"))))
        screenshot.shoot("debug_apres_skip")
    }

    // ---------------------------------------------------------------- EN-9945 : fenêtre de félicitations
    // Hors mode « forcé » (pas de clic sur le logo) : le faux summary est injecté et la décision est celle de prod.

    private val allDone get() = WelcomeJourneyStep.entries.map { it.doneEvent }

    /** Les e2e coupent les animations ; ici on les rétablit le temps du test pour voir tomber les confettis. */
    @Test
    fun fenetreDeFelicitationsFaitTomberLesConfettis() {
        val uiAutomation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        uiAutomation.executeShellCommand("settings put global animator_duration_scale 1").close()
        Thread.sleep(500)
        try {
            val device = androidx.test.uiautomator.UiDevice.getInstance(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation())
            val dir = java.io.File("/sdcard/Download/test_screenshot/confettis_en_chute").apply { deleteRecursively(); mkdirs() }
            // Captures en continu depuis un autre fil : le test principal attend l'écran « au repos », donc la fin
            // de la pluie, avant de reprendre la main. Les confettis ne tombent que quelques secondes.
            val shots = Thread {
                repeat(24) { i ->
                    device.takeScreenshot(java.io.File(dir, "%02d_confettis_en_chute.png".format(i + 1)))
                    Thread.sleep(250)
                }
            }
            shots.start()
            triggerJourney(allDone)
            shots.join()
            androidx.test.uiautomator.Configurator.getInstance().waitForIdleTimeout = 0
            assertTrue(
                "La vue de confettis fait partie de la fenêtre de félicitations",
                device.wait(androidx.test.uiautomator.Until.hasObject(androidx.test.uiautomator.By.res(packageName(), "confetti_view")), 8000)
            )
        } finally {
            androidx.test.uiautomator.Configurator.getInstance().waitForIdleTimeout = 10_000
            uiAutomation.executeShellCommand("settings put global animator_duration_scale 0").close()
        }
    }

    @Test
    fun parcoursCompletMasqueLEncartEtAfficheLaFenetreDeFelicitations() {
        triggerJourney(allDone)
        screenshot.shoot("apres_declenchement", settleMs = 1500)
        // Plus d'encart vert, et le parcours terminé disparaît de l'accueil
        composeRule.onAllNodesWithText("Intégration complète", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText(JOURNEY_TITLE).assertCountEquals(0)
        // Fenêtre : titre, texte, bouton et croix
        congratText(R.string.welcome_journey_congrat_title).check(matches(isDisplayed()))
        congratText(R.string.welcome_journey_congrat_text).check(matches(isDisplayed()))
        congrat(R.id.btn_lets_go).check(matches(allOf(isDisplayed(), withText("C'est parti !"))))
        congrat(R.id.ui_pop_close).check(matches(isDisplayed()))
        // Les confettis tombent par-dessus la fenêtre, sauf si les animations sont coupées sur l'appareil
        val animationsOn = android.provider.Settings.Global.getFloat(
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
        ) != 0f
        if (animationsOn) {
            congrat(R.id.confetti_view).check(matches(isDisplayed()))
        } else {
            congrat(R.id.confetti_view).check(matches(org.hamcrest.Matchers.not(isDisplayed())))
        }
        screenshot.shoot("fenetre_felicitations", settleMs = 1000)

        // « C'est parti ! » ferme la fenêtre et laisse sur l'accueil
        congrat(R.id.btn_lets_go).perform(click())
        assertNoCongrat()
        waitForHome()
        screenshot.shoot("accueil_apres_felicitations")

        // La croix ferme aussi la fenêtre (drapeau réinitialisé pour la rejouer)
        clearCongratFlag()
        triggerJourney(allDone)
        congrat(R.id.ui_pop_close).check(matches(isDisplayed())).perform(click())
        assertNoCongrat()
    }

    @Test
    fun uneEtapeRestantAFaireNAffichePasDeFenetre() {
        triggerJourney(allDone.take(3))
        assertNoCongrat()
        composeRule.onNodeWithText(JOURNEY_TITLE).assertExists()
        screenshot.shoot("trois_etapes_sur_quatre")
    }

    @Test
    fun uneEtapePasseeCompteCommeFranchie() {
        triggerJourney(
            listOf(
                WelcomeJourneyStep.VIDEO.doneEvent,
                WelcomeJourneyStep.NATIONAL_GROUP.skippedEvent,
                WelcomeJourneyStep.WEBINAR.doneEvent,
                WelcomeJourneyStep.PAPOTAGES.skippedEvent,
            )
        )
        congrat(R.id.btn_lets_go).check(matches(isDisplayed()))
        composeRule.onAllNodesWithText(JOURNEY_TITLE).assertCountEquals(0)
    }

    @Test
    fun laFenetreNEstAfficheeQuUneSeuleFois() {
        triggerJourney(allDone)
        congrat(R.id.btn_lets_go).check(matches(isDisplayed())).perform(click())
        assertNoCongrat()

        // Nouveau passage sur l'accueil, parcours toujours terminé : rien ne s'affiche
        triggerJourney(allDone)
        assertNoCongrat()
        val id = EntourageApplication.get().me()?.id ?: error("pas d'utilisateur")
        assertTrue(
            "Le drapeau « vue » est posé",
            EntourageApplication.get().sharedPreferences.getBoolean(WelcomeJourneyCongrat.seenKey(id), false)
        )
    }

    @Test
    fun parcoursMasqueParLUtilisateurNAffichePasDeFenetre() {
        val id = EntourageApplication.get().me()?.id ?: error("pas d'utilisateur")
        EntourageApplication.get().sharedPreferences.edit(commit = true) {
            putBoolean("PREF_WELCOME_JOURNEY_HIDDEN_$id", true)
        }
        triggerJourney(allDone)
        assertNoCongrat()
        composeRule.onAllNodesWithText(JOURNEY_TITLE).assertCountEquals(0)
    }

    // ---------------------------------------------------------------- helpers

    /** Clic sur le logo (debug) pour forcer l'affichage, puis injection du faux summary. */
    /**
     * Le clic sur le logo force l'affichage du parcours (mode debug) et ouvre au passage le
     * panneau « DEBUG parcours de bienvenue », qui recouvre le parcours sur les captures : on le
     * masque, sauf pour le test qui porte sur ce panneau ([keepDebugPanel]).
     */
    private fun showJourney(events: List<String>, keepDebugPanel: Boolean = false) {
        waitForHome()
        composeRule.onAllNodesWithContentDescription(string(R.string.app_name))[0].performClick()
        composeRule.activityRule.scenario.onActivity { activity ->
            HomeComposeFragment.summaryEventsOverride = events
            val home = findHomeFragment(activity.supportFragmentManager)
                ?: error("HomeComposeFragment introuvable")
            home.handleWelcomeJourneyState(Summary())
            if (!keepDebugPanel) {
                activity.findViewById<android.view.ViewGroup>(android.R.id.content)
                    .findViewWithTag<android.view.View>("debug_journey_panel")
                    ?.visibility = android.view.View.GONE
            }
        }
        composeRule.waitForIdle()
        // Le parcours n'est affiché qu'une fois les 4 premières requêtes terminées (skeleton)
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithText(JOURNEY_TITLE).fetchSemanticsNodes().isNotEmpty()
        }
        scrollToJourneyTop()
    }

    /**
     * Décision de prod (sans le mode forcé du logo) : on injecte le faux summary et on rejoue la décision, comme
     * à un passage sur l'accueil. Le dernier passage est daté d'aujourd'hui pour ne pas déclencher le retrait par
     * inactivité.
     */
    private fun triggerJourney(events: List<String>) {
        waitForHome()
        val id = EntourageApplication.get().me()?.id ?: error("pas d'utilisateur")
        EntourageApplication.get().sharedPreferences.edit(commit = true) {
            putLong("PREF_WELCOME_JOURNEY_LAST_CONNECTION_$id", System.currentTimeMillis())
        }
        composeRule.activityRule.scenario.onActivity { activity ->
            HomeComposeFragment.summaryEventsOverride = events
            val home = findHomeFragment(activity.supportFragmentManager)
                ?: error("HomeComposeFragment introuvable")
            home.handleWelcomeJourneyState(Summary())
        }
        composeRule.waitForIdle()
        onIdle()
    }

    /** Vue de la fenêtre de félicitations : elle vit dans sa propre fenêtre, qu'on attend puis qu'on vise explicitement. */
    private fun congrat(id: Int): androidx.test.espresso.ViewInteraction {
        device.wait(Until.hasObject(By.res(packageName(), "btn_lets_go")), 10_000)
        return onView(withId(id)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
    }

    private fun congratText(res: Int): androidx.test.espresso.ViewInteraction {
        device.wait(Until.hasObject(By.res(packageName(), "btn_lets_go")), 10_000)
        return onView(withText(string(res))).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
    }

    /** La fenêtre n'est pas (ou plus) affichée : on laisse à une éventuelle fenêtre le temps d'apparaître / de se fermer. */
    private fun assertNoCongrat() {
        device.wait(Until.gone(By.res(packageName(), "btn_lets_go")), 10_000)
        assertTrue("La fenêtre de félicitations est affichée", !device.hasObject(By.res(packageName(), "btn_lets_go")))
    }

    private fun clearCongratFlag() {
        val id = EntourageApplication.get().me()?.id ?: return
        EntourageApplication.get().sharedPreferences.edit(commit = true) {
            remove(WelcomeJourneyCongrat.seenKey(id))
        }
    }

    private fun waitForHome() {
        composeRule.waitUntil(40_000) {
            composeRule.onAllNodesWithContentDescription(string(R.string.app_name)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun findHomeFragment(fm: FragmentManager): HomeComposeFragment? {
        for (fragment: Fragment in fm.fragments) {
            if (fragment is HomeComposeFragment) return fragment
            findHomeFragment(fragment.childFragmentManager)?.let { return it }
        }
        return null
    }

    /** Carrousel horizontal des cartes d'étape (EN-9938) : on le fait défiler pour amener l'étape à l'écran. */
    private fun reveal(step: WelcomeJourneyStep) {
        scrollToJourneyTop()
        composeRule.onNodeWithTag(JOURNEY_CAROUSEL_TAG).performScrollToIndex(step.index - 1)
        composeRule.waitForIdle()
    }

    /** Le parcours est le premier item de la liste Compose de la home. */
    private fun scrollToJourneyTop() {
        composeRule.onNode(
            hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        ).performScrollToIndex(0)
        composeRule.waitForIdle()
    }

    private fun stubDestinations() {
        val cancelled = Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
        intending(hasComponent(WelcomeEventsListActivity::class.java.name)).respondWith(cancelled)
        intending(hasComponent(NationalGroupsActivity::class.java.name)).respondWith(cancelled)
    }

    private fun packageName() = InstrumentationRegistry.getInstrumentation().targetContext.packageName

    // Le bouton est cherché dans la carte de l'étape : un même libellé ("Voir les événements", "Découvrir les
    // groupes") peut aussi apparaître ailleurs sur la home.
    private fun buttonNode(step: WelcomeJourneyStep) = composeRule.onNode(
        hasText(
            when (step) {
                WelcomeJourneyStep.VIDEO -> string(R.string.welcome_video_cta)
                WelcomeJourneyStep.NATIONAL_GROUP -> "Découvrir les groupes"
                WelcomeJourneyStep.WEBINAR -> "Voir les prochaines dates"
                WelcomeJourneyStep.PAPOTAGES -> string(R.string.welcome_step4_cta)
            }
        ) and hasAncestorCard(step)
    )

    private fun skipNode(step: WelcomeJourneyStep) = linkNode(step, string(R.string.welcome_journey_skip_step))

    private fun redoNode(step: WelcomeJourneyStep) = linkNode(step, string(R.string.welcome_journey_redo_step))

    /**
     * Lien "Passer" / "Découvrir" de l'étape : les liens sont dans l'ordre des étapes, et seuls ceux dont
     * l'état s'y prête sont affichés. On les distingue donc par leur position parmi les cartes.
     */
    private fun linkNode(step: WelcomeJourneyStep, label: String) =
        composeRule.onNode(hasText(label) and hasAncestorCard(step))

    private fun hasAncestorCard(step: WelcomeJourneyStep) =
        androidx.compose.ui.test.hasAnyAncestor(hasText(STEP_TITLES[step.index - 1]))

    private fun clearHiddenFlag() {
        val id = EntourageApplication.get().me()?.id ?: return
        EntourageApplication.get().sharedPreferences.edit(commit = true) {
            remove("PREF_WELCOME_JOURNEY_HIDDEN_$id")
        }
        clearCongratFlag()
    }

    private companion object {
        const val JOURNEY_TITLE = "Votre parcours de bienvenue"
        val STEP_TITLES = listOf(
            "1 min pour tout comprendre",
            "Rejoignez un groupe qui vous ressemble",
            "Rencontrez l'équipe en visio",
            "Participez à un premier événement"
        )
    }
}
