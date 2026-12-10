package social.entourage.android.e2e

import android.Manifest
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import social.entourage.android.grantPermissionsRule
import org.junit.rules.TestRule
import androidx.test.uiautomator.UiDevice
import org.hamcrest.Matcher
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import social.entourage.android.EntourageApplication
import social.entourage.android.MainActivity
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin

/**
 * Scénario E2E « pagination » côté écran : on ouvre chaque onglet à liste paginée, on défile vers le bas
 * et on vérifie que la page suivante se charge (le nombre d'éléments de l'adapter dépasse la taille d'une
 * page). Un défilement infini qui ne se déclenche plus laisse la liste figée à la première page.
 *
 * Régression visée en premier lieu : l'onglet Groupes chargeait « mes groupes » dans le même drapeau
 * « dernière page » que la liste principale ; un compte avec moins de 10 groupes perdait la pagination.
 * Le compte de test n'ayant que peu de groupes, `paginationOngletGroupes` la reproduit tel quel.
 *
 * Les tailles de page (10 groupes, 20 événements, 10 entraide) sont celles de l'app ; on exige un peu plus
 * qu'une page pleine pour qu'un éventuel en-tête de liste ne fasse pas passer un test à tort.
 * Les tests sont ignorés quand l'API ne renvoie pas de page 2 (preprod vide) : voir
 * [PaginationApiScenarioTest] pour le contrat côté serveur.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class ListPaginationScenarioTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("pagination_listes")
    private val device: UiDevice by lazy {
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    private val permissionRule: TestRule = grantPermissionsRule(
        Manifest.permission.POST_NOTIFICATIONS
    )
    private val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @get:Rule
    val chain: RuleChain = RuleChain
        .outerRule(permissionRule)
        .around(activityRule)

    private val api get() = EntourageApplication.get().apiModule

    @Before
    fun setUp() {
        activityRule.scenario.onActivity { activity ->
            super.setUp(activity)
        }
    }

    @Test
    fun paginationOngletGroupes() {
        val second = api.groupRequest.getAllGroups(2, PaginationApiScenarioTest.GROUPS_PER_PAGE)
            .execute().body()?.allGroups.orEmpty()
        assumeTrue("Pas de seconde page de groupes sur la preprod", second.size >= 2)

        openTab(R.id.navigation_groups)
        scrollUntilMoreThanOnePage(
            list = "groupes", listId = R.id.recyclerViewVertical,
            perPage = PaginationApiScenarioTest.GROUPS_PER_PAGE
        )
    }

    @Test
    fun paginationOngletEvenements() {
        val second = api.eventsRequest.getAllEvents(
            2, PaginationApiScenarioTest.EVENTS_PER_PAGE, 100, 48.8566, 2.3522, "future"
        ).execute().body()?.allEvents.orEmpty()
        assumeTrue("Pas de seconde page d'événements sur la preprod", second.size >= 2)

        openTab(R.id.navigation_events)
        scrollUntilMoreThanOnePage(
            list = "événements", listId = R.id.recycler_view,
            perPage = PaginationApiScenarioTest.EVENTS_PER_PAGE
        )
    }

    @Test
    fun paginationOngletEntraide() {
        val second = api.actionsRequest.getAllActionsDemand(
            2, PaginationApiScenarioTest.ACTIONS_PER_PAGE, null, 100, 48.8566, 2.3522
        ).execute().body()?.allActions.orEmpty()
        assumeTrue("Pas de seconde page d'entraide sur la preprod", second.size >= 2)

        openTab(R.id.navigation_donations)
        scrollUntilMoreThanOnePage(
            list = "entraide", listId = R.id.recycler_view,
            perPage = PaginationApiScenarioTest.ACTIONS_PER_PAGE
        )
    }

    private fun openTab(navId: Int) {
        checkNoPopUpOnHome()
        onView(withId(navId)).perform(click())
    }

    /**
     * Défile vers le bas jusqu'à ce que la liste affichée dépasse [perPage] éléments (la page 2 est arrivée),
     * dans la limite de [MAX_SWIPES] gestes. Échoue sinon.
     */
    private fun scrollUntilMoreThanOnePage(list: String, listId: Int, perPage: Int) {
        waitForList(listId)
        screenshot.shoot("${list}_debut")

        var count = itemCount(listId)
        var swipes = 0
        while (count <= perPage + 1 && swipes < MAX_SWIPES) {
            swipeUp()
            // Laisse le temps à la requête de la page suivante de revenir et à l'adapter de se remplir.
            Thread.sleep(SETTLE_MS)
            count = itemCount(listId)
            swipes++
        }
        screenshot.shoot("${list}_apres_defilement")

        assertTrue(
            "Liste « $list » : $count éléments après $swipes défilements, la page suivante " +
                "(taille de page $perPage) ne s'est pas chargée",
            count > perPage + 1
        )
    }

    private fun swipeUp() {
        val width = device.displayWidth
        val height = device.displayHeight
        device.swipe(width / 2, (height * 0.8).toInt(), width / 2, (height * 0.25).toInt(), SWIPE_STEPS)
    }

    private fun waitForList(listId: Int) {
        val deadline = System.currentTimeMillis() + LIST_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            if (runCatching { itemCount(listId) }.getOrDefault(0) > 0) return
            Thread.sleep(500)
        }
        error("La liste ${resourceName(listId)} n'affiche aucun élément après ${LIST_TIMEOUT_MS / 1000} s")
    }

    private fun resourceName(id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.resources.getResourceEntryName(id)

    /** Nombre d'éléments de l'adapter du RecyclerView affiché portant cet id. */
    private fun itemCount(listId: Int): Int {
        var count = 0
        onView(allOf(withId(listId), isDisplayed())).perform(object : ViewAction {
            override fun getConstraints(): Matcher<View> = isAssignableFrom(RecyclerView::class.java)
            override fun getDescription() = "lit le nombre d'éléments de la liste"
            override fun perform(uiController: UiController, view: View) {
                count = (view as RecyclerView).adapter?.itemCount ?: 0
            }
        })
        return count
    }

    companion object {
        // Les cartes d'événement occupent près d'un demi-écran (davantage avec une police agrandie) :
        // 12 gestes n'atteignent pas la fin de la première page sur certains appareils
        private const val MAX_SWIPES = 30
        private const val SWIPE_STEPS = 20
        private const val SETTLE_MS = 1_500L
        private const val LIST_TIMEOUT_MS = 20_000L
    }
}
