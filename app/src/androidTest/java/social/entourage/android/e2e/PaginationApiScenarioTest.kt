package social.entourage.android.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import retrofit2.Call
import social.entourage.android.EntourageApplication
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.api.OnboardingAPI
import social.entourage.android.api.model.Action
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Group
import social.entourage.android.api.request.ContribsListWrapper
import social.entourage.android.api.request.DemandsListWrapper
import social.entourage.android.api.request.EventsListWrapper
import social.entourage.android.api.request.GroupsListWrapper

/**
 * Scénario E2E « pagination » côté API : pour chaque liste paginée de l'app, on appelle la page 1 puis
 * la page 2 avec la taille de page que l'app utilise vraiment, à travers le VRAI pipeline Retrofit
 * (preprod, compte de test). Lecture seule.
 *
 * L'app décide qu'elle est arrivée au bout d'une liste quand une page renvoie MOINS d'éléments que la
 * taille demandée (`isLastPage`). Ce test fige donc le contrat dont dépend ce mécanisme :
 *  - une page ne dépasse jamais la taille demandée ;
 *  - si la page 2 contient des éléments, la page 1 était pleine (sinon l'app s'arrêterait avant) ;
 *  - les pages 1 et 2 ne partagent aucun élément (sinon doublons, ou la même page renvoyée deux fois).
 *
 * Les tailles de page sont recopiées de l'app : `groupPerPage` (groupes, 10), `EVENTS_PER_PAGE`
 * (événements, 20) et `ActionsPresenter.EVENTS_PER_PAGE` (entraide, 10). Si l'une change, ce test doit suivre.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class PaginationApiScenarioTest : EntourageTestAfterLogin() {

    private val api get() = EntourageApplication.get().apiModule
    private val lat = 48.8566
    private val lng = 2.3522

    @Before
    fun login() {
        if (!EntourageApplication.get().authenticationController.isAuthenticated) {
            OnboardingAPI.getInstance().syncLogin(E2ECredentials.PHONE, E2ECredentials.PASSWORD) { ok, _, _ ->
                if (!ok) throw Exception("E2E: la connexion prealable a echoue")
            }
        }
    }

    private fun myId(): Int = EntourageApplication.get().me()?.id ?: 0

    /** Charge les pages 1 et 2 de [fetch] et vérifie le contrat de pagination. */
    private fun <W, T> checkPagination(
        name: String,
        perPage: Int,
        fetch: (page: Int) -> Call<W>,
        itemsOf: (W) -> List<T>,
        idOf: (T) -> Int?
    ) {
        fun load(page: Int): List<T> {
            val response = fetch(page).execute()
            assertTrue("$name page $page : HTTP ${response.code()}", response.isSuccessful)
            val body = response.body() ?: error("$name page $page : corps vide")
            return itemsOf(body)
        }

        val first = load(1)
        val second = load(2)

        assertTrue("$name : la page 1 renvoie ${first.size} éléments pour per=$perPage", first.size <= perPage)
        assertTrue("$name : la page 2 renvoie ${second.size} éléments pour per=$perPage", second.size <= perPage)
        if (second.isNotEmpty()) {
            assertEquals(
                "$name : la page 2 contient des éléments mais la page 1 n'est pas pleine : " +
                    "l'app croirait être à la dernière page après la page 1",
                perPage, first.size
            )
            val firstIds = first.mapNotNull(idOf).toSet()
            val overlap = second.mapNotNull(idOf).filter { it in firstIds }
            assertTrue("$name : les pages 1 et 2 partagent des éléments ($overlap)", overlap.isEmpty())
        }
    }

    @Test
    fun paginationDesGroupes() = checkPagination<GroupsListWrapper, Group>(
        name = "neighborhoods", perPage = GROUPS_PER_PAGE,
        fetch = { page -> api.groupRequest.getAllGroups(page, GROUPS_PER_PAGE) },
        itemsOf = { it.allGroups }, idOf = { it.id }
    )

    @Test
    fun paginationDeMesGroupes() = checkPagination<GroupsListWrapper, Group>(
        name = "users/{me}/neighborhoods", perPage = GROUPS_PER_PAGE,
        fetch = { page -> api.groupRequest.getMyGroups(myId(), page, GROUPS_PER_PAGE) },
        itemsOf = { it.allGroups }, idOf = { it.id }
    )

    @Test
    fun paginationDesEvenements() = checkPagination<EventsListWrapper, Events>(
        name = "outings", perPage = EVENTS_PER_PAGE,
        fetch = { page -> api.eventsRequest.getAllEvents(page, EVENTS_PER_PAGE, 100, lat, lng, "future") },
        itemsOf = { it.allEvents }, idOf = { it.id }
    )

    @Test
    fun paginationDeMesEvenements() = checkPagination<EventsListWrapper, Events>(
        name = "users/{me}/outings", perPage = EVENTS_PER_PAGE,
        fetch = { page -> api.eventsRequest.getMyEvents(myId(), page, EVENTS_PER_PAGE, 100, lat, lng) },
        itemsOf = { it.allEvents }, idOf = { it.id }
    )

    @Test
    fun paginationDesDemandes() = checkPagination<DemandsListWrapper, Action>(
        name = "solicitations", perPage = ACTIONS_PER_PAGE,
        fetch = { page -> api.actionsRequest.getAllActionsDemand(page, ACTIONS_PER_PAGE, null, 100, lat, lng) },
        itemsOf = { it.allActions }, idOf = { it.id }
    )

    @Test
    fun paginationDesContributions() = checkPagination<ContribsListWrapper, Action>(
        name = "contributions", perPage = ACTIONS_PER_PAGE,
        fetch = { page -> api.actionsRequest.getAllActionsContrib(page, ACTIONS_PER_PAGE, null, 100, lat, lng) },
        itemsOf = { it.allActions }, idOf = { it.id }
    )

    /**
     * Garde-fou sur la donnée : sans au moins deux pages de groupes sur la preprod, les tests d'écran
     * (défilement jusqu'à la page suivante) ne prouvent rien et sont ignorés.
     */
    @Test
    fun lePreprodAAssezDeGroupesPourPaginer() {
        val second = api.groupRequest.getAllGroups(2, GROUPS_PER_PAGE).execute().body()?.allGroups.orEmpty()
        assumeTrue("La preprod a moins de ${GROUPS_PER_PAGE + 1} groupes publics", second.isNotEmpty())
    }

    companion object {
        const val GROUPS_PER_PAGE = 10
        const val EVENTS_PER_PAGE = 20
        const val ACTIONS_PER_PAGE = 10
    }
}
