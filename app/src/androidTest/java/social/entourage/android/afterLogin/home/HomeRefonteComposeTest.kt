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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotDisplayed
import social.entourage.android.api.model.EventMetadata
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Status
import social.entourage.android.home.compose.UPCOMING_EVENTS_LIST_TAG
import java.util.Date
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
        var eventCreate = 0
        var eventGuide = 0
    }

    private fun actions(clicks: Clicks = Clicks()) = HomeActions(
        onAvatarClick = {}, onNotifClick = {}, onLogoClick = null,
        onJourneyStep = {}, onJourneySkip = {}, onJourneyHide = {},
        onEventsAll = { clicks.eventsAll++ },
        onEventCreate = { clicks.eventCreate++ },
        onEventGuide = { clicks.eventGuide++ },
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
        assertTrue("Zone tactile >= 48 dp (trouvé ${linkBounds.height / density} dp)", linkBounds.height >= 48f * density - 1f)
        assertTrue("Zone tactile en largeur >= 48 dp", linkBounds.width >= 48f * density - 1f)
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
            // Étape à faire : ~150 dp ; terminée ou passée (sans bouton) : hauteur du contenu, sans grand vide en bas
            val todo = n == 2 || n == 4
            if (todo) {
                assertTrue("Carte $n compacte (hauteur ${cardHeightDp(n)} dp, cible ~150)", cardHeightDp(n) in 148f..180f)
            } else {
                assertTrue("Carte $n terminée ou passée à la hauteur du contenu (${cardHeightDp(n)} dp)", cardHeightDp(n) in 90f..(if (n == 1) 148f else 180f))
            }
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
        for (n in 1..4) {
            revealStep(n)
            assertNoTextCutIn("welcome_journey_step_$n")
        }
        revealStep(3)
        shoot("home_parcours_police_agrandie", "police_x2_carte_3")
        revealStep(1)
        shoot("home_parcours_police_agrandie", "police_x2_carte_1")
    }

    // ------------------------------------------------------------------ EN-9940 : 3 contenus au plus, « Voir tout » conservé

    @Test
    fun contenus_troisAuMaximumEtVoirToutConserveAvecUnADeuxContenus() {
        assertEquals(3, social.entourage.android.home.homePedagosToDiscover(pedagos(5)).size)
        assertEquals(0, social.entourage.android.home.homePedagosToDiscover(List(5) { Pedago(id = it + 1, name = "Lu ${it + 1}", watched = true, html = "<p>x</p>") }).size)
        val ui = loadedUi().apply { pedagos = pedagos(1); pedagoTitleVisible = true }
        show(ui)
        for (n in 1..3) {
            val shown = social.entourage.android.home.homePedagosToDiscover(pedagos(n))
            assertEquals(n, shown.size)
            ui.pedagos = shown
            compose.waitForIdle()
            homeList().performScrollToNode(hasText(string(R.string.home_title_discover_contents)))
            compose.onNodeWithText(string(R.string.home_see_all)).assertIsDisplayed()
            // La liste est paresseuse : seules les cartes visibles sont composées, jamais plus de n
            val composed = compose.onAllNodes(hasText("Contenu ", substring = true)).fetchSemanticsNodes().size
            assertTrue("$composed cartes composées pour $n contenus", composed in 1..n)
        }
    }

    // ------------------------------------------------------------------ EN-9938 : compteur, numéro d'étape, sous-titre, boutons

    private fun journeyCounterText() = compose.onNodeWithTag("welcome_journey_progress_count", useUnmergedTree = true)

    @Test
    fun parcours_compteurVisiblePluralise() {
        val cases = listOf(
            listOf(WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO) to "0 étape faite sur 4",
            listOf(WelcomeJourneyState.DONE, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO) to "1 étape faite sur 4",
            listOf(WelcomeJourneyState.DONE, WelcomeJourneyState.DONE, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO) to "2 étapes faites sur 4",
            // Une étape passée ne compte pas : comme les capsules remplies
            listOf(WelcomeJourneyState.DONE, WelcomeJourneyState.SKIPPED, WelcomeJourneyState.SKIPPED, WelcomeJourneyState.TODO) to "1 étape faite sur 4",
        )
        val ui = journeyUi(*cases[0].first.toTypedArray())
        show(ui)
        for ((states, expected) in cases) {
            ui.journeyStates = states
            compose.waitForIdle()
            homeList().performScrollToIndex(0)
            journeyCounterText().assertIsDisplayed()
            compose.onNode(hasText(expected), useUnmergedTree = true).assertIsDisplayed()
            val counter = journeyCounterText().fetchSemanticsNode().boundsInRoot
            val bar = compose.onNode(
                androidx.compose.ui.test.hasContentDescription(expected), useUnmergedTree = true
            ).fetchSemanticsNode().boundsInRoot
            assertTrue("Compteur à droite des capsules", counter.left >= bar.right - 1f)
            if (states.count { it == WelcomeJourneyState.DONE } == 2) shoot("home_parcours_compteur", "deux_etapes_faites")
        }
    }

    @Test
    fun parcours_numeroDEtapeSurLesQuatreCartesDontTermineeEtPassee() {
        show(journeyUi(WelcomeJourneyState.DONE, WelcomeJourneyState.TODO, WelcomeJourneyState.SKIPPED, WelcomeJourneyState.TODO))
        for (n in 1..4) {
            revealStep(n)
            compose.onNode(hasText("Étape $n") and hasAnyAncestor(hasTestTag("welcome_journey_step_$n")), useUnmergedTree = true)
                .assertIsDisplayed()
            // Au-dessus du titre
            val number = compose.onNodeWithTag("welcome_journey_step_number_$n", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val title = compose.onNode(hasText(stepTitles[n - 1]) and hasAnyAncestor(hasTestTag("welcome_journey_step_$n")), useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            assertTrue("« Étape $n » au-dessus du titre", number.bottom <= title.top + 1f)
        }
        revealStep(1)
        shoot("home_parcours_numero_etape", "etape_1_terminee")
        revealStep(3)
        shoot("home_parcours_numero_etape", "etape_3_passee")
    }

    @Test
    fun parcours_sousTitreCoupeA2LignesEtBoutonsPleinEtContour() {
        show(journeyUi(WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO))
        revealStep(3)
        val desc = compose.onNode(hasText("Une session d'accueil", substring = true), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        desc.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.first()
        assertEquals("Sous-titre limité à 2 lignes", 2, layout.lineCount)
        assertTrue("Sous-titre coupé après la 2e ligne", layout.isLineEllipsized(1))
        // Première étape à faire : bouton plein ; les autres : bouton en contour
        revealStep(1)
        compose.onNode(hasTestTag("welcome_journey_button_primary") and hasAnyAncestor(hasTestTag("welcome_journey_step_1")), useUnmergedTree = true).assertIsDisplayed()
        for (n in 2..4) {
            revealStep(n)
            compose.onNode(hasTestTag("welcome_journey_button_outlined") and hasAnyAncestor(hasTestTag("welcome_journey_step_$n")), useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun parcours_etapeTermineeCocheTermineEtAucunBouton() {
        show(journeyUi(WelcomeJourneyState.DONE, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO, WelcomeJourneyState.TODO))
        revealStep(1)
        compose.onNode(hasText("Terminé") and hasAnyAncestor(hasTestTag("welcome_journey_step_1")), useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodes(hasTestTag("welcome_journey_button_primary") and hasAnyAncestor(hasTestTag("welcome_journey_step_1")), useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodes(hasTestTag("welcome_journey_button_outlined") and hasAnyAncestor(hasTestTag("welcome_journey_step_1")), useUnmergedTree = true).assertCountEquals(0)
    }

    // ------------------------------------------------------------------ EN-9939 : photo de la carte d'événement

    @Test
    fun evenements_photoPleineHauteurDe90dpColleeAGauche() {
        showUpcoming(upcomingUi(HomeUpcomingEvent(ev(1, 1, "Café des voisins"), registered = false)))
        revealUpcoming()
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val card = compose.onNodeWithTag("home_upcoming_event_1").fetchSemanticsNode().boundsInRoot
        val photo = compose.onNodeWithTag("home_upcoming_event_photo_1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("Photo de 90 dp de large", 90f, photo.width / density, 1f)
        // Cadre de 1 dp : la photo est à l'intérieur du cadre, collée à gauche
        assertEquals("Photo collée à gauche", card.left, photo.left, 2f * density)
        assertEquals("Photo pleine hauteur", card.height, photo.height, 3f * density)
    }

    private fun titleHasOverflow(title: String): Boolean {
        val node = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()?.isCut() ?: false
    }

    // ------------------------------------------------------------------ EN-9939 : Événements à venir

    private val day = 24 * 3_600_000L

    /** Sans autre indication, aucune suggestion proposée : le moteur est présent mais ne montre ni prochain pas ni autres pistes. */
    private fun showUpcoming(ui: HomeUiState, clicks: Clicks = Clicks(), fontScale: Float = 1f) =
        show(ui, clicks, slots = FakeSlots(hero = false, explorer = false), fontScale = fontScale)

    private fun ev(
        id: Int,
        inDays: Int,
        title: String = "Événement numéro $id",
        member: Boolean = false,
        online: Boolean = false,
        status: Status = Status.OPEN,
        place: String = "12 rue des Lilas, Lyon",
    ) = Events(
        id = id,
        title = title,
        member = member,
        online = online,
        status = status,
        metadata = EventMetadata(
            startsAt = Date(System.currentTimeMillis() + inDays * day + 3 * 3_600_000L),
            endsAt = Date(System.currentTimeMillis() + inDays * day + 5 * 3_600_000L),
            displayAddress = place,
        ),
    )

    private fun upcomingUi(vararg items: HomeUpcomingEvent) = loadedUi().apply { upcomingEvents = items.toList() }

    private fun upcomingTitleBounds() = compose.onNodeWithText(string(R.string.home_upcoming_events_title))
        .fetchSemanticsNode().boundsInRoot

    private fun revealUpcoming() {
        homeList().performScrollToNode(hasText(string(R.string.home_upcoming_events_title)))
        compose.waitForIdle()
    }

    private fun cardCount(): Int = compose.onNodeWithTag(UPCOMING_EVENTS_LIST_TAG).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.CollectionInfo)?.columnCount ?: -1

    /** Texte vraiment coupé : une ligne se termine par des points de suspension (`hasVisualOverflow` signale à tort des textes entiers). */
    private fun TextLayoutResult.isCut() = (0 until lineCount).any { isLineEllipsized(it) }

    /** Aucun texte de la carte [tag] n'est coupé (ni points de suspension, ni débord). */
    private fun assertNoTextCutIn(tag: String) {
        val nodes = compose.onAllNodes(hasAnyAncestor(hasTestTag(tag)) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("Aucun texte trouvé dans $tag", nodes.isNotEmpty())
        nodes.forEach { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            assertEquals("Texte coupé dans $tag : « $text »", false, results.firstOrNull()?.isCut() ?: false)
        }
    }

    private fun textHasOverflow(text: String): Boolean {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()?.isCut() ?: false
    }

    @Test
    fun evenements_inscritEtNonInscritAvecVoirToutEtDateCourte() {
        val clicks = Clicks()
        showUpcoming(
            upcomingUi(
                HomeUpcomingEvent(ev(1, 1, "Café des voisins", member = true), registered = true),
                HomeUpcomingEvent(ev(2, 3, "Atelier cuisine partagée", member = true, online = true), registered = true),
                HomeUpcomingEvent(ev(3, 4, "Balade au parc"), registered = false),
            ),
            clicks,
        )
        revealUpcoming()
        compose.onNodeWithText(string(R.string.home_upcoming_events_title)).assertIsDisplayed()
        compose.onNodeWithText("Mes événements").assertDoesNotExist()

        // « Voir tout » à droite du titre, zone tactile >= 44 dp
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val link = compose.onNodeWithText(string(R.string.home_see_all))
        val linkBounds = link.fetchSemanticsNode().boundsInRoot
        val titleBounds = upcomingTitleBounds()
        assertTrue("« Voir tout » à droite du titre", linkBounds.left > titleBounds.right - 1f)
        assertTrue("« Voir tout » sur la ligne du titre", kotlin.math.abs(linkBounds.center.y - titleBounds.center.y) < 30f * density)
        assertTrue("Zone tactile >= 48 dp", linkBounds.height >= 48f * density - 1f)

        // Pastille « Inscrit » sur les deux inscrits, pas sur la carte non inscrite (la liste ne compose que les cartes visibles)
        val badge = string(R.string.home_upcoming_events_registered_badge)
        fun badgesIn(cardId: Int) = compose.onAllNodes(hasText(badge) and hasAnyAncestor(hasTestTag("home_upcoming_event_$cardId")), useUnmergedTree = true)
        for (index in 0..2) {
            compose.onNodeWithTag(UPCOMING_EVENTS_LIST_TAG).performScrollToIndex(index)
            compose.waitForIdle()
            badgesIn(index + 1).assertCountEquals(if (index < 2) 1 else 0)
        }
        compose.onNodeWithTag(UPCOMING_EVENTS_LIST_TAG).performScrollToIndex(0)
        compose.waitForIdle()

        // Date courte : « Jeu. 11 déc. à 18 h » (jour abrégé en capitale, pas d'heure en « HH:mm »)
        val dateRegex = Regex("""^\p{Lu}\p{L}+\. \d{1,2} \p{L}+\.? à \d{1,2} h( \d{2})?$""")
        val dates = compose.onAllNodes(hasText("à", substring = true) and hasText(" h", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text }
        assertTrue("Au moins une date courte (trouvé : $dates)", dates.isNotEmpty())
        dates.forEach { assertTrue("Format de date « $it »", dateRegex.matches(it)) }
        shoot("home_evenements_a_venir", "inscrits_puis_non_inscrit_avec_voir_tout")

        link.performClick()
        assertEquals(1, clicks.eventsAll)
    }

    /** Cas limite (b) : aucun événement -> carte « Rencontrez vos voisins », ni « Voir tout » ni « Voir les événements ». */
    @Test
    fun evenements_aucunEvenement_etatVideSansVoirToutNiVoirLesEvenements() {
        val clicks = Clicks()
        showUpcoming(loadedUi().apply { upcomingEvents = emptyList() }, clicks)
        revealUpcoming()
        compose.onNodeWithText(string(R.string.home_upcoming_events_title)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.home_upcoming_events_empty_title)).assertIsDisplayed()
        // Sous-titre sur deux lignes : une phrase par ligne
        val subtitle = string(R.string.home_upcoming_events_empty_subtitle)
        assertEquals("Il n'y a pas d'événements pour le moment.\nVous pouvez en proposer un et inviter vos voisins.", subtitle)
        compose.onNodeWithText(subtitle).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.home_upcoming_events_empty_create)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.home_upcoming_events_empty_guide)).assertIsDisplayed()
        compose.onAllNodesWithText(string(R.string.home_see_all)).assertCountEquals(0)
        compose.onNodeWithText("Voir les événements").assertDoesNotExist()
        compose.onNodeWithTag(UPCOMING_EVENTS_LIST_TAG).assertDoesNotExist()
        shoot("home_evenements_a_venir_etat_vide", "rencontrez_vos_voisins")

        compose.onNodeWithText(string(R.string.home_upcoming_events_empty_create)).performClick()
        assertEquals(1, clicks.eventCreate)
        compose.onNodeWithText(string(R.string.home_upcoming_events_empty_guide)).performClick()
        assertEquals(1, clicks.eventGuide)
        assertEquals(0, clicks.eventsAll)
    }

    /** Cas limite (c) : un événement dans les deux listes n'a qu'une carte ; plus de 5 -> 5, inscrits d'abord. */
    @Test
    fun evenements_doublonUneSeuleCarteEtCinqMaximumInscritsDabord() {
        val registered = listOf(ev(1, 9, "Inscrit un", member = true), ev(2, 10, "Inscrit deux", member = true), ev(3, 11, "Inscrit trois", member = true))
        // L'événement 2 est aussi dans la liste de l'onglet (cas du doublon) ; les autres sont plus proches dans le temps.
        val nearby = listOf(ev(2, 10, "Inscrit deux", member = true), ev(10, 1), ev(11, 2), ev(12, 3), ev(13, 4), ev(14, 5))
        val merged = homeUpcomingEvents(registered, nearby)
        showUpcoming(loadedUi().apply { upcomingEvents = merged })
        revealUpcoming()
        assertEquals("5 cartes au maximum", 5, cardCount())
        assertEquals(listOf(1, 2, 3, 10, 11), merged.map { it.event.id })
        // Le doublon n'apparaît qu'une fois
        compose.onAllNodesWithText("Inscrit deux", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithTag(UPCOMING_EVENTS_LIST_TAG).performScrollToIndex(4)
        compose.waitForIdle()
        compose.onNodeWithTag("home_upcoming_event_11").assertExists()
        compose.onNodeWithTag("home_upcoming_event_12").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1_500) // les cartes nouvellement composées glissent depuis la droite
        compose.waitForIdle()
        shoot("home_evenements_a_venir_cinq_max", "cinquieme_carte_apres_defilement")
        compose.onNodeWithTag(UPCOMING_EVENTS_LIST_TAG).performScrollToIndex(0)
        compose.waitForIdle()
        shoot("home_evenements_a_venir_cinq_max", "cinq_cartes_inscrits_en_premier")
    }

    /** Cas limite (d) : parcours affiché, aucune suggestion -> le carrousel seul, « Événements à venir » juste dessous. */
    @Test
    fun evenements_sansSuggestionRemontentJusteSousLeCarrousel() {
        val ui = upcomingUi(HomeUpcomingEvent(ev(1, 2, member = true), true), HomeUpcomingEvent(ev(2, 3), false)).apply {
            journeyVisible = true
        }
        show(ui, slots = FakeSlots(hero = false, explorer = false))
        compose.onNodeWithText("Votre parcours de bienvenue").assertIsDisplayed()
        compose.onNodeWithText(string(R.string.home_upcoming_events_title)).assertIsDisplayed()
        val carousel = compose.onNodeWithTag(JOURNEY_CAROUSEL_TAG).fetchSemanticsNode().boundsInRoot
        val upcoming = upcomingTitleBounds()
        assertTrue("« Événements à venir » est sous le carrousel", upcoming.top > carousel.bottom)
        // ... et avant « Vos outils solidaires »
        val tools = compose.onNodeWithText("Vos outils solidaires").fetchSemanticsNode().boundsInRoot
        assertTrue("« Événements à venir » est avant les outils solidaires", upcoming.top < tools.top)
        shoot("home_evenements_a_venir_sans_suggestion", "carrousel_puis_evenements_a_venir")
    }

    /** Avec des suggestions, la section reste sous elles. */
    @Test
    fun evenements_avecSuggestionsRestentSousLesSuggestions() {
        show(
            upcomingUi(HomeUpcomingEvent(ev(1, 2, member = true), true)).apply { journeyVisible = false },
            slots = FakeSlots(hero = true, explorer = true),
        )
        val hero = compose.onNodeWithText("Une idée de rencontre pour vous").fetchSemanticsNode().boundsInRoot
        val explorer = compose.onNodeWithText("D'autres occasions de se retrouver").fetchSemanticsNode().boundsInRoot
        val upcoming = upcomingTitleBounds()
        assertTrue(hero.top < explorer.top)
        assertTrue("La section reste sous les suggestions", upcoming.top > explorer.top)
        shoot("home_evenements_a_venir_avec_suggestion", "sous_les_suggestions")
    }

    /** Cas limite (e) : l'appel des événements proches échoue -> les inscrits s'affichent quand même. */
    @Test
    fun evenements_appelDesProchesEnEchecLesInscritsSAffichent() {
        val registered = listOf(ev(1, 2, "Café des voisins", member = true), ev(2, 4, "Atelier couture", member = true))
        val section = homeUpcomingSection(registered, registeredFailed = false, nearby = null, nearbyFailed = true)
        requireNotNull(section) { "La section doit s'afficher avec les seuls inscrits" }
        showUpcoming(loadedUi().apply { upcomingEvents = section })
        revealUpcoming()
        assertEquals(2, cardCount())
        compose.onAllNodesWithText(string(R.string.home_upcoming_events_registered_badge), useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithText(string(R.string.home_see_all)).assertIsDisplayed()
        shoot("home_evenements_a_venir_proches_en_echec", "inscrits_seuls")
    }

    /** Police agrandie : les cartes grandissent, la date, le lieu et les boutons ne sont pas coupés. */
    @Test
    fun evenements_policeAgrandieLesCartesGrandissentSansCouperLeTexte() {
        val items = arrayOf(
            HomeUpcomingEvent(ev(1, 2, "Café des voisins du quartier", member = true, place = "Maison de quartier, Lyon"), true),
            HomeUpcomingEvent(ev(2, 3, "Balade au parc", place = "Parc de la Tête d'Or, Lyon"), false),
        )
        showUpcoming(upcomingUi(*items))
        revealUpcoming()
        // Hauteur réelle de la carte (size) : boundsInRoot est rognée par le bord de l'écran, et une carte agrandie
        // peut dépasser la zone visible
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val normal = compose.onNodeWithTag("home_upcoming_event_1").fetchSemanticsNode().size.height / density
        assertTrue("Carte d'au moins 110 dp (trouvé $normal)", normal >= 110f - 1f)

        fontScaleState.value = 2f
        compose.waitForIdle()
        revealUpcoming()
        val big = compose.onNodeWithTag("home_upcoming_event_1").fetchSemanticsNode().size.height / density
        assertTrue("La carte grandit avec la police ($normal dp -> $big dp)", big > normal + 5f)
        val dateText = compose.onAllNodes(hasText("à", substring = true) and hasText(" h", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().first().config.getOrNull(SemanticsProperties.Text)!!.first().text
        assertEquals("Date non coupée", false, textHasOverflow(dateText))
        assertNoTextCutIn("home_upcoming_event_1")
        assertNoTextCutIn("home_upcoming_event_2")
        shoot("home_evenements_a_venir_police_agrandie", "cartes_police_x2")
    }

    /** État vide en police agrandie : tous les textes et boutons restent entiers. */
    @Test
    fun evenements_policeAgrandieEtatVideSansCouperLeTexte() {
        showUpcoming(loadedUi().apply { upcomingEvents = emptyList() }, fontScale = 2f)
        revealUpcoming()
        homeList().performScrollToNode(hasText(string(R.string.home_upcoming_events_empty_guide)))
        compose.waitForIdle()
        shoot("home_evenements_a_venir_police_agrandie", "etat_vide_police_x2")
        for (id in listOf(R.string.home_upcoming_events_empty_title, R.string.home_upcoming_events_empty_subtitle,
            R.string.home_upcoming_events_empty_create, R.string.home_upcoming_events_empty_guide)) {
            assertEquals("« ${string(id)} » coupé", false, textHasOverflow(string(id)))
        }
        // Le bouton : texte entier (vérifié aussi sur la capture) et dans l'écran.
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        val button = compose.onNodeWithText(string(R.string.home_upcoming_events_empty_create)).fetchSemanticsNode().boundsInRoot
        assertTrue("Bouton « Proposer un événement » dans l'écran", button.left >= 0f && button.right <= width)
        compose.onNodeWithText(string(R.string.home_upcoming_events_empty_create)).assertIsDisplayed()
    }
}
