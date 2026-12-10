package social.entourage.android.home

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import social.entourage.android.home.WelcomeJourneyState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import social.entourage.android.suggestion.HomeSuggestionSlots
import social.entourage.android.home.compose.JOURNEY_CAROUSEL_TAG
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertIsDisplayed
import java.util.Locale
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.R
import social.entourage.android.api.model.Pedago
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.home.compose.HomeActions
import social.entourage.android.home.compose.HomeScreen
import social.entourage.android.home.compose.HomeUiState

/**
 * Refonte de la home (EN-9937) : l'écran [HomeScreen] est rendu avec un état injecté, sans réseau ni compte de test.
 * C'est ce qui permet de forcer les cas limites (aucun contenu, aucun événement, plus de 5 événements, etc.) que le
 * compte de staging des scénarios E2E ne garantit pas. Les captures vont dans test_screenshot/home_refonte_*.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class HomeRefonteComposeTest {

    @get:Rule
    val compose = createComposeRule()

    private val shotsByScenario = HashMap<String, E2EScreenshot>()
    private fun shoot(scenario: String, label: String, settleMs: Long = 0) =
        shotsByScenario.getOrPut(scenario) { E2EScreenshot(scenario) }.shoot(label, settleMs)

    /** L'app tourne en français quelle que soit la langue de l'appareil ; ce test (ComponentActivity nue) le force. */
    private val frContext: Context by lazy {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(Locale.FRENCH) })
    }

    private fun string(id: Int) = frContext.getString(id)

    class Clicks {
        var pedagoList = 0
        var eventsAll = 0
    }

    private fun actions(clicks: Clicks = Clicks()) = HomeActions(
        onAvatarClick = {}, onNotifClick = {}, onLogoClick = null,
        onJourneyStep = {}, onJourneySkip = {}, onJourneyHide = {},
        onEventsAll = { clicks.eventsAll++ },
        onToolsMap = {}, onToolsPedago = { clicks.pedagoList++ }, onToolsCharter = {}, onToolsDonate = {},
        onPedagoClick = {},
        onConnectionAction = {}, onConnectionDismiss = {}, onNextStepAction = {}, onNextStepDismiss = {},
    )

    /** Moteur de suggestions factice : zones « Votre prochain pas » et autres pistes, visibles ou non. */
    private class FakeSlots(hero: Boolean, explorer: Boolean = false) : HomeSuggestionSlots {
        override val heroVisibleInCompose = hero
        override val explorerVisibleInCompose = explorer

        @Composable
        override fun HeroItem() {
            Text("Une idée de rencontre pour vous", modifier = Modifier.padding(16.dp))
        }

        @Composable
        override fun ExplorerItem() {
            Text("D'autres occasions de se retrouver", modifier = Modifier.padding(16.dp))
        }
    }

    private fun loadedUi() = HomeUiState().also { it.contentShown = true }

    private val fontScaleState = mutableStateOf(1f)

    private fun show(
        ui: HomeUiState,
        clicks: Clicks = Clicks(),
        slots: HomeSuggestionSlots? = null,
        fontScale: Float = 1f,
    ) {
        fontScaleState.value = fontScale
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides frContext,
                LocalConfiguration provides frContext.resources.configuration,
                LocalDensity provides Density(LocalDensity.current.density, fontScale = fontScaleState.value),
            ) { HomeScreen(ui = ui, actions = actions(clicks), suggestionSection = slots) }
        }
        compose.waitForIdle()
        // L'animation d'entrée de la liste (jusqu'à ~1 s) doit être finie avant de mesurer ou de capturer.
        Thread.sleep(1_500)
        compose.waitForIdle()
    }

    private fun homeList() = compose.onNode(
        hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
    )

    private fun scrollToEnd() {
        val info = homeList().fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo)
        homeList().performScrollToIndex(((info?.rowCount ?: 1) - 1).coerceAtLeast(0))
        compose.waitForIdle()
    }

    private fun pedagos(n: Int) = List(n) { Pedago(id = it + 1, name = "Contenu ${it + 1}", watched = false, html = "<p>x</p>") }

    // ------------------------------------------------------------------ EN-9940 : Voir tout

    @Test
    fun contenus_voirToutAFaceDuTitreEtOuvreLaListeComplete() {
        val ui = loadedUi().apply { pedagos = pedagos(3); pedagoTitleVisible = true }
        val clicks = Clicks()
        show(ui, clicks)
        val titre = string(R.string.home_title_discover_contents)
        homeList().performScrollToNode(hasText(titre))
        compose.onNodeWithText(titre).assertIsDisplayed()

        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val link = compose.onNodeWithText(string(R.string.home_see_all))
        link.assertIsDisplayed()
        val titleBounds = compose.onNodeWithText(titre).fetchSemanticsNode().boundsInRoot
        val linkBounds = link.fetchSemanticsNode().boundsInRoot
        assertTrue("« Voir tout » doit être à droite du titre", linkBounds.left > titleBounds.left)
        assertTrue("« Voir tout » doit être sur la ligne du titre", kotlin.math.abs(linkBounds.center.y - titleBounds.center.y) < 30f * density)
        assertTrue("Zone tactile >= 44 dp (trouvé ${linkBounds.height / density} dp)", linkBounds.height >= 44f * density - 1f)
        compose.onNodeWithText("Voir tous les contenus").assertDoesNotExist()
        scrollToEnd()
        shoot("home_contenus_voir_tout", "section_avec_voir_tout")

        link.performClick()
        assertEquals(1, clicks.pedagoList)
    }

    /** Cas limite (a) : tous les contenus lus -> ni titre ni « Voir tout » (même si l'accueil a d'autres « Voir tout »). */
    @Test
    fun contenus_aucunContenuNonLu_pasDeSectionNiDeVoirTout() {
        val ui = loadedUi().apply { pedagos = emptyList(); pedagoTitleVisible = false }
        show(ui)
        homeList().performScrollToNode(hasText(string(R.string.home_title_tools)))
        compose.onNodeWithText(string(R.string.home_title_tools)).assertIsDisplayed()
        compose.onAllNodesWithText(string(R.string.home_title_discover_contents)).assertCountEquals(0)
        compose.onAllNodesWithText(string(R.string.home_see_all)).assertCountEquals(0)
        compose.onAllNodesWithText("Voir tous les contenus").assertCountEquals(0)
        scrollToEnd()
        shoot("home_contenus_aucun_non_lu", "ni_titre_ni_voir_tout")
    }

    // ------------------------------------------------------------------ EN-9938 : parcours en carrousel

    private val journeyTitle = "Votre parcours de bienvenue"
    private val stepTitles = listOf(
        "1 min pour tout comprendre",
        "Rejoignez un groupe qui vous ressemble",
        "Rencontrez l'équipe en visio",
        "Participez à un premier événement",
    )

    private fun journeyUi(vararg states: WelcomeJourneyState) = loadedUi().apply {
        journeyVisible = true
        journeyStates = states.toList()
    }

    private fun revealStep(n: Int) {
        homeList().performScrollToIndex(0)
        compose.onNodeWithTag(JOURNEY_CAROUSEL_TAG).performScrollToIndex(n - 1)
        compose.waitForIdle()
    }

    private fun cardHeightDp(n: Int): Float {
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        return compose.onNodeWithTag("welcome_journey_step_$n").fetchSemanticsNode().boundsInRoot.height / density
    }

    @Test
    fun parcours_carrouselDeQuatreCartesCompactesEtSuggestionDessous() {
        show(
            journeyUi(WelcomeJourneyState.DONE, WelcomeJourneyState.TODO, WelcomeJourneyState.SKIPPED, WelcomeJourneyState.TODO),
            slots = FakeSlots(hero = true, explorer = true),
        )
        compose.onNodeWithText(journeyTitle).assertIsDisplayed()
        shoot("home_parcours_carrousel", "carrousel_et_suggestion_dessous")

        // Les 4 cartes, dans l'ordre, en défilement horizontal
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        for (n in 1..4) {
            revealStep(n)
            compose.onNodeWithTag("welcome_journey_step_$n").assertIsDisplayed()
            val width = compose.onNodeWithTag("welcome_journey_step_$n").fetchSemanticsNode().boundsInRoot.width / density
            assertEquals("Largeur d'une carte (dp)", 300f, width, 1f)
            assertTrue("Carte $n compacte (hauteur ${cardHeightDp(n)} dp, cible ~150)", cardHeightDp(n) in 148f..180f)
            shoot("home_parcours_carrousel", "carte_$n")
        }
        // La suggestion est affichée juste en dessous du parcours, avec les autres pistes
        homeList().performScrollToIndex(0)
        val hero = compose.onNodeWithText("Une idée de rencontre pour vous")
        hero.assertIsDisplayed()
        compose.onNodeWithText("D'autres occasions de se retrouver").assertExists()
        val progressTop = compose.onNodeWithText(string(R.string.welcome_journey_subtitle_progress)).fetchSemanticsNode().boundsInRoot.top
        assertTrue("La suggestion est sous le message d'encouragement du parcours",
            hero.fetchSemanticsNode().boundsInRoot.top > progressTop)
    }

    @Test
    fun parcours_boutonPleinPourLaProchaineEtapeEtPasserSurLaMemeLigne() {
        show(journeyUi(WelcomeJourneyState.DONE, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO))
        revealStep(2)
        val button = compose.onNodeWithText("Découvrir les groupes", useUnmergedTree = true)
        button.assertIsDisplayed()
        compose.onNodeWithText("Voir les groupes").assertDoesNotExist()
        compose.onNodeWithText("Passer cette étape").assertDoesNotExist()
        val skip = compose.onNode(hasText("Passer") and hasAnyAncestor(hasTestTag("welcome_journey_step_2")), useUnmergedTree = true)
        skip.assertIsDisplayed()
        val b = button.fetchSemanticsNode().boundsInRoot
        val k = skip.fetchSemanticsNode().boundsInRoot
        assertTrue("Bouton et « Passer » sur la même ligne", kotlin.math.abs(b.center.y - k.center.y) < 20f)
        assertTrue("« Passer » à droite du bouton", k.left >= b.right - 1f)
        // Les cartes 3 et 4 (à faire, mais pas la prochaine) ont aussi leur « Passer » : les trois sont distincts
        for (n in 3..4) {
            revealStep(n)
            compose.onNode(hasText("Passer") and hasAnyAncestor(hasTestTag("welcome_journey_step_$n")), useUnmergedTree = true).assertIsDisplayed()
        }
        revealStep(2)
        shoot("home_parcours_boutons", "prochaine_etape_bouton_plein")
    }

    /** Cas limite (f) : étape terminée -> ni bouton d'action ni « Passer », y compris l'étape vidéo. */
    @Test
    fun parcours_etapeTermineeSansAucunBouton() {
        show(journeyUi(WelcomeJourneyState.DONE, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO))
        revealStep(1)
        compose.onNodeWithTag("welcome_journey_step_1").assertIsDisplayed()
        compose.onNodeWithText("Terminé", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.welcome_video_cta)).assertDoesNotExist()
        compose.onNodeWithText("Revoir la vidéo").assertDoesNotExist()
        compose.onAllNodes(hasText("Passer") and hasAnyAncestor(hasTestTag("welcome_journey_step_1")), useUnmergedTree = true)
            .assertCountEquals(0)
        shoot("home_parcours_etape_terminee", "etape_video_terminee_sans_bouton")
    }

    @Test
    fun parcours_etapePasseeAfficheLeBadgeEtDecouvrirCetteEtape() {
        show(journeyUi(WelcomeJourneyState.DONE, WelcomeJourneyState.TODO, WelcomeJourneyState.SKIPPED, WelcomeJourneyState.TODO))
        revealStep(3)
        compose.onNodeWithText(string(R.string.welcome_journey_badge_skipped), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.welcome_journey_redo_step), useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodes(hasText("Passer") and hasAnyAncestor(hasTestTag("welcome_journey_step_3")), useUnmergedTree = true)
            .assertCountEquals(0)
        shoot("home_parcours_etape_passee", "etape_passee")
    }

    /** Cas limite (d) : parcours affiché sans aucune suggestion -> le carrousel seul, sans zone vide. */
    @Test
    fun parcours_sansSuggestionAfficheLeCarrouselSeul() {
        show(journeyUi(WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO),
            slots = FakeSlots(hero = false, explorer = false))
        compose.onNodeWithText(journeyTitle).assertIsDisplayed()
        compose.onNodeWithTag(JOURNEY_CAROUSEL_TAG).assertIsDisplayed()
        compose.onNodeWithText("Une idée de rencontre pour vous").assertDoesNotExist()
        compose.onNodeWithText("D'autres occasions de se retrouver").assertDoesNotExist()
        shoot("home_parcours_sans_suggestion", "carrousel_seul")
    }

    /** Cas limite : police système agrandie -> les cartes grandissent, aucun texte de titre ni de bouton n'est coupé. */
    @Test
    fun parcours_policeAgrandieLesCartesGrandissentSansCouperLeTexte() {
        val states = journeyUi(WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO)
        show(states, fontScale = 1f)
        val normalHeight = cardHeightDp(1)
        val normalTitleCut = titleHasOverflow(stepTitles[0])
        assertEquals(false, normalTitleCut)

        // Même écran, police système x2
        fontScaleState.value = 2f
        compose.waitForIdle()
        val bigHeight = cardHeightDp(1)
        assertTrue("La carte grandit avec la police ($normalHeight dp -> $bigHeight dp)", bigHeight > normalHeight + 20f)
        for (n in 1..4) {
            revealStep(n)
            assertEquals("Titre de l'étape $n coupé", false, titleHasOverflow(stepTitles[n - 1]))
        }
        revealStep(3)
        shoot("home_parcours_police_agrandie", "police_x2_carte_3")
        revealStep(1)
        shoot("home_parcours_police_agrandie", "police_x2_carte_1")
    }

    private fun titleHasOverflow(title: String): Boolean {
        val node = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()?.hasVisualOverflow ?: false
    }
}
