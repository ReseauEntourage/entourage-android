package social.entourage.android.home

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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

    private val shots = E2EScreenshot("home_refonte")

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

    private fun loadedUi() = HomeUiState().also { it.contentShown = true }

    private fun show(ui: HomeUiState, clicks: Clicks = Clicks()) {
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides frContext,
                LocalConfiguration provides frContext.resources.configuration,
            ) { HomeScreen(ui = ui, actions = actions(clicks), suggestionSection = null) }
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
        shots.shoot("contenus_voir_tout")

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
        shots.shoot("contenus_aucun_contenu_non_lu")
    }
}
