package social.entourage.android.e2e

import android.Manifest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import social.entourage.android.grantPermissionsRule
import org.junit.rules.TestRule
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import social.entourage.android.MainActivity
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.home.HomeComposeFragment
import social.entourage.android.home.HomeUpcomingEvent
import social.entourage.android.home.compose.HomeUiState
import social.entourage.android.home.compose.JOURNEY_CAROUSEL_TAG
import social.entourage.android.home.pedago.PedagoListActivity

/**
 * Scénario E2E "connecté" : affichage de la home (Compose, [HomeComposeFragment]).
 * Couvre EN-9355 (suppression de la card "Hors Zone") : vérifie que la home
 * s'affiche sans erreur et que le wording de l'ancienne card HZ n'est plus présent.
 * Un screenshot est pris à chaque vue / action pour vérifier visuellement le déroulé.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class HomeScenarioTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("home")

    private val permissionRule: TestRule = grantPermissionsRule(
        Manifest.permission.POST_NOTIFICATIONS
    )
    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val chain: RuleChain = RuleChain
        .outerRule(permissionRule)
        .around(composeRule)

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
    }

    @Test
    fun affichageHomeSansCardHorsZone() {
        checkNoPopUpOnHome()
        waitForHome()
        screenshot.shoot("accueil")

        // La home Compose est affichée : le logo de l'en-tête est visible
        composeRule.onAllNodesWithContentDescription(string(R.string.app_name))[0].assertIsDisplayed()

        // EN-9355 : la card "Hors Zone" ("Tiens, ça semble un peu calme par ici…") a été retirée de la home.
        composeRule.onNodeWithText("Tiens, ça semble un peu calme par ici…").assertDoesNotExist()
        screenshot.shoot("accueil_sans_card_hz")
    }

    /**
     * Le titre "Contenus à découvrir" ne s'affiche que s'il reste au moins un contenu pédagogique
     * non lu (même règle que sur iOS) : jamais de titre orphelin au-dessus d'une liste vide.
     * Les contenus déjà lus dépendent du compte de test : on vérifie la cohérence titre / contenus
     * dans les deux cas, sans supposer qu'il en reste.
     */
    @Test
    fun titreContenusADecouvrirSeulementSiDesContenusSontAffiches() {
        checkNoPopUpOnHome()
        val contentCount = waitForPedagoSection()
        val titre = string(R.string.home_title_discover_contents)
        val list = composeRule.onNode(homeListMatcher())

        // Le titre et les contenus sont tout en bas de la liste : on la fait défiler jusqu'à eux.
        val titleDisplayed = if (contentCount > 0) {
            list.performScrollToNode(hasText(titre))
            composeRule.onNodeWithText(titre).assertIsDisplayed()
            true
        } else {
            val lastIndex = lastIndexOfHomeList()
            list.performScrollToIndex(lastIndex)
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText(titre).fetchSemanticsNodes().isNotEmpty()
        }
        screenshot.shoot("accueil_contenus_a_decouvrir")

        assertEquals(
            "Le titre \"Contenus à découvrir\" doit être affiché si et seulement s'il reste des contenus " +
                "(contenus : $contentCount, titre affiché : $titleDisplayed)",
            contentCount > 0,
            titleDisplayed
        )
    }

    /**
     * EN-9939 : la section « Événements à venir » fusionne les inscriptions et les événements proches (5 au maximum,
     * inscrits d'abord), avec « Voir tout » à droite du titre qui ouvre l'onglet Événements. Sans événement, la carte
     * « Rencontrez vos voisins » remplace la liste : ni « Voir tout » ni « Voir les événements ». Le contenu dépend du
     * compte de test : on vérifie la cohérence dans les deux cas (les cas limites sont dans `HomeRefonteComposeTest`).
     */
    @Test
    fun sectionEvenementsAVenirCartesOuEtatVide() {
        checkNoPopUpOnHome()
        waitForPedagoSection()
        var upcoming: List<HomeUpcomingEvent>? = null
        val start = System.currentTimeMillis()
        while (upcoming == null && System.currentTimeMillis() - start < 30_000) {
            composeRule.activityRule.scenario.onActivity { activity ->
                upcoming = findHomeFragment(activity.supportFragmentManager)?.let { homeUi(it) }?.upcomingEvents
            }
            if (upcoming == null) Thread.sleep(250)
        }
        val events = requireNotNull(upcoming) { "La section \"Événements à venir\" n'a jamais été chargée sur la home" }
        assertTrue("5 événements au maximum (trouvés : ${events.size})", events.size <= 5)
        assertEquals("Les inscrits passent avant les autres", events.sortedBy { !it.registered }.map { it.event.id }, events.map { it.event.id })
        assertEquals("Pas de doublon", events.size, events.map { it.event.id }.distinct().size)

        val titre = string(R.string.home_upcoming_events_title)
        val voirTout = string(R.string.home_see_all)
        val list = composeRule.onNode(homeListMatcher())
        list.performScrollToNode(hasText(titre))
        composeRule.onNodeWithText(titre).assertIsDisplayed()
        composeRule.onNodeWithText("Mes événements").assertDoesNotExist()

        if (events.isEmpty()) {
            // La carte vide est sous le titre : sur un petit écran, ses éléments peuvent être hors de la zone visible
            listOf(
                R.string.home_upcoming_events_empty_title,
                R.string.home_upcoming_events_empty_subtitle,
                R.string.home_upcoming_events_empty_create,
                R.string.home_upcoming_events_empty_guide,
            ).forEach { id ->
                list.performScrollToNode(hasText(string(id)))
                composeRule.onNodeWithText(string(id)).assertIsDisplayed()
            }
            // « Voir les événements » reste le bouton de l'étape 4 du parcours de bienvenue (carrousel) : seul ce
            // bouton peut exister, jamais un lien de la section vide
            composeRule.onAllNodes(
                hasText(string(R.string.welcome_step4_cta)) and !hasAnyAncestor(hasTestTag(JOURNEY_CAROUSEL_TAG))
            ).assertCountEquals(0)
            val titleY = composeRule.onNodeWithText(titre).fetchSemanticsNode().boundsInRoot.center.y
            val sameRow = composeRule.onAllNodesWithText(voirTout).fetchSemanticsNodes()
                .any { kotlin.math.abs(it.boundsInRoot.center.y - titleY) < 60f }
            assertTrue("Pas de « Voir tout » à l'état vide", !sameRow)
            screenshot.shoot("evenements_a_venir_etat_vide")
            return
        }

        val titleY = composeRule.onNodeWithText(titre).fetchSemanticsNode().boundsInRoot.center.y
        val seeAll = composeRule.onAllNodesWithText(voirTout).fetchSemanticsNodes()
            .indexOfFirst { kotlin.math.abs(it.boundsInRoot.center.y - titleY) < 60f }
        assertTrue("« Voir tout » à droite du titre « Événements à venir »", seeAll >= 0)
        events.firstOrNull { it.registered }?.let {
            // Les cartes sont sous le titre : on amène la pastille à l'écran avant de la vérifier
            val badge = string(R.string.home_upcoming_events_registered_badge)
            list.performScrollToNode(hasText(badge))
            composeRule.onAllNodesWithText(badge)[0].assertIsDisplayed()
        }
        events.firstOrNull { !it.registered }?.let {
            assertTrue("Une carte non inscrite n'a pas de pastille",
                composeRule.onAllNodesWithText(string(R.string.home_upcoming_events_registered_badge)).fetchSemanticsNodes().size <= events.count { e -> e.registered })
        }
        screenshot.shoot("evenements_a_venir_cartes")

        // « Voir tout » ouvre l'onglet Événements (il est sur la ligne du titre, qu'on ramène à l'écran)
        list.performScrollToNode(hasText(titre))
        composeRule.onAllNodesWithText(voirTout)[seeAll].performClick()
        composeRule.waitUntil(10_000) { eventsTabSelected() }
        screenshot.shoot("evenements_a_venir_voir_tout_onglet_evenements")
    }

    private fun eventsTabSelected(): Boolean {
        var selected = false
        composeRule.activityRule.scenario.onActivity { activity ->
            selected = activity.findViewById<com.google.android.material.bottomnavigation.BottomNavigationView>(R.id.nav_view)
                ?.selectedItemId == R.id.navigation_events
        }
        return selected
    }

    /**
     * EN-9940 : « Voir tout » à droite du titre « Contenus à découvrir » ouvre la liste complète des contenus ; le
     * lien du bas « Voir tous les contenus » n'existe plus. Sans contenu non lu (le compte de test peut les avoir
     * tous lus), ni le titre ni « Voir tout » ne sont affichés. Les deux cas sont vérifiés, rien n'est ignoré.
     */
    @Test
    fun voirToutDesContenusOuvreLaListeComplete() {
        checkNoPopUpOnHome()
        val contentCount = waitForPedagoSection()
        val titre = string(R.string.home_title_discover_contents)
        val voirTout = string(R.string.home_see_all)
        val list = composeRule.onNode(homeListMatcher())

        assertTrue("Au plus 3 contenus sur l'accueil (trouvés : $contentCount)", contentCount <= 3)
        if (contentCount == 0) {
            list.performScrollToIndex(lastIndexOfHomeList())
            composeRule.waitForIdle()
            composeRule.onNodeWithText(titre).assertDoesNotExist()
            composeRule.onNodeWithText("Voir tous les contenus").assertDoesNotExist()
            screenshot.shoot("sans_contenu_non_lu_ni_titre_ni_voir_tout")
            return
        }

        list.performScrollToNode(hasText(titre))
        composeRule.onNodeWithText(titre).assertIsDisplayed()
        // « Voir tout » est sur la même ligne que le titre (d'autres sections peuvent avoir leur propre lien)
        val titleCenterY = composeRule.onNodeWithText(titre).fetchSemanticsNode().boundsInRoot.center.y
        val seeAllNodes = composeRule.onAllNodesWithText(voirTout).fetchSemanticsNodes()
        val index = seeAllNodes.indexOfFirst { kotlin.math.abs(it.boundsInRoot.center.y - titleCenterY) < 60f }
        assertTrue("Aucun \"Voir tout\" à droite du titre \"Contenus à découvrir\"", index >= 0)
        val link = composeRule.onAllNodesWithText(voirTout)[index]
        link.assertIsDisplayed()
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        assertTrue(
            "Zone tactile de « Voir tout » d'au moins 44 dp (trouvé : ${seeAllNodes[index].boundsInRoot.height / density} dp)",
            seeAllNodes[index].boundsInRoot.height >= 44f * density - 1f
        )
        composeRule.onNodeWithText("Voir tous les contenus").assertDoesNotExist()
        screenshot.shoot("contenus_a_decouvrir_voir_tout")

        link.performClick()
        waitForActivity(PedagoListActivity::class.java)
        screenshot.shoot("liste_complete_des_contenus", settleMs = 1_000)
    }

    private fun waitForActivity(clazz: Class<*>) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < 15_000) {
            var found = false
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                found = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .any { clazz.isInstance(it) }
            }
            if (found) return
            Thread.sleep(250)
        }
        error("${clazz.simpleName} ne s'est jamais affichée")
    }

    // ---------------------------------------------------------------- helpers

    private fun homeListMatcher() = hasScrollToIndexAction() and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private fun lastIndexOfHomeList(): Int {
        val info = composeRule.onNode(homeListMatcher()).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.CollectionInfo)
        return ((info?.rowCount ?: 1) - 1).coerceAtLeast(0)
    }

    private fun waitForHome() {
        composeRule.waitUntil(40_000) {
            composeRule.onAllNodesWithContentDescription(string(R.string.app_name)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * Le contenu remplace le squelette une fois les 4 premières requêtes terminées, puis la section est
     * alimentée par les ressources pédagogiques. Retourne le nombre de contenus affichés.
     */
    private fun waitForPedagoSection(): Int {
        val start = System.currentTimeMillis()
        var contentShownAt: Long? = null
        while (System.currentTimeMillis() - start < 40_000) {
            var shown = false
            var count = 0
            composeRule.activityRule.scenario.onActivity { activity ->
                val ui = findHomeFragment(activity.supportFragmentManager)?.let { homeUi(it) }
                if (ui != null && ui.contentShown) {
                    shown = true
                    count = ui.pedagos.size
                    // Titre et contenus doivent toujours aller ensemble
                    assertEquals(ui.pedagos.isNotEmpty(), ui.pedagoTitleVisible)
                }
            }
            if (shown) {
                val since = contentShownAt ?: System.currentTimeMillis().also { contentShownAt = it }
                // Laisse arriver la réponse des contenus pédagogiques si elle n'était pas encore là
                if (count > 0 || System.currentTimeMillis() - since > 8_000) return count
            }
            Thread.sleep(250)
        }
        error("La section \"Contenus à découvrir\" n'a jamais été alimentée sur la home")
    }

    /** `ui` est privé dans le fragment : lecture par réflexion, sans toucher au code de l'app. */
    private fun homeUi(fragment: HomeComposeFragment): HomeUiState =
        HomeComposeFragment::class.java.getDeclaredField("ui")
            .apply { isAccessible = true }
            .get(fragment) as HomeUiState

    private fun findHomeFragment(fm: FragmentManager): HomeComposeFragment? {
        for (fragment: Fragment in fm.fragments) {
            if (fragment is HomeComposeFragment) return fragment
            findHomeFragment(fragment.childFragmentManager)?.let { return it }
        }
        return null
    }
}
