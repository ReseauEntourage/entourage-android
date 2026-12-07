package social.entourage.android.enhanced_onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import social.entourage.android.api.model.EventMetadata
import social.entourage.android.api.model.Events
import java.util.Date

/** Chargement des événements de l'écran de fin d'onboarding (EN-9894, design D3). */
class OnboardingEventsLoaderTest {

    private val perPage = 3

    private fun events(range: IntRange) = range.map { Events(id = it, title = "e$it") }

    /** Réponses scriptées par (page, intérêts) ; une entrée absente répond une liste vide, `null` simule un échec réseau. */
    private class Script(val responses: Map<Pair<Int, String>, List<Events>?>) {
        val calls = mutableListOf<Pair<Int, String>>()
        fun fetch(page: Int, interests: String, onResult: (List<Events>?) -> Unit) {
            calls += page to interests
            onResult(responses[page to interests] ?: if (responses.containsKey(page to interests)) null else emptyList())
        }
    }

    private class Result {
        var firstPage: List<Events>? = null
        var firstPageCount = 0
        var filteredByInterests: Boolean? = null
        val nextPages = mutableListOf<List<Events>>()
        val all get() = firstPage.orEmpty() + nextPages.flatten()
    }

    private fun run(script: Script, interests: String, loader: OnboardingEventsLoader = OnboardingEventsLoader(perPage, script::fetch)): Result {
        val result = Result()
        loader.load(
            interests,
            onFirstPage = { events, filtered -> result.firstPage = events; result.filteredByInterests = filtered; result.firstPageCount++ },
            onNextPage = { result.nextPages += it },
        )
        return result
    }

    @Test fun interestsFilterReturnsEvents() {
        val script = Script(mapOf((1 to "sport") to events(1..2)))
        val result = run(script, "sport")
        assertEquals(events(1..2), result.firstPage)
        assertEquals(true, result.filteredByInterests)
        assertEquals(listOf(1 to "sport"), script.calls)
    }

    @Test fun emptyInterestFilterFallsBackToWholeZone() {
        val script = Script(mapOf((1 to "sport") to emptyList(), (1 to "") to events(1..2)))
        val result = run(script, "sport")
        assertEquals(events(1..2), result.firstPage)
        assertEquals(false, result.filteredByInterests)
        assertEquals(listOf(1 to "sport", 1 to ""), script.calls)
    }

    @Test fun noInterestsLoadsTheZoneOnlyOnce() {
        val script = Script(mapOf((1 to "") to events(1..1)))
        val result = run(script, "")
        assertEquals(events(1..1), result.firstPage)
        assertEquals(listOf(1 to ""), script.calls)
    }

    @Test fun emptyZoneGivesNoEvent() {
        val script = Script(emptyMap())
        val result = run(script, "sport")
        assertEquals(emptyList<Events>(), result.firstPage)
        assertEquals(1, result.firstPageCount)
        assertEquals(listOf(1 to "sport", 1 to ""), script.calls)
    }

    @Test fun networkFailureGivesNoEventInsteadOfBlocking() {
        val script = Script(mapOf((1 to "sport") to null, (1 to "") to null))
        val result = run(script, "sport")
        assertEquals(emptyList<Events>(), result.firstPage)
    }

    @Test fun paginatesUntilIncompletePage() {
        val script = Script(
            mapOf(
                (1 to "sport") to events(1..3),
                (2 to "sport") to events(4..6),
                (3 to "sport") to events(7..8),
            )
        )
        val result = run(script, "sport")
        assertEquals(events(1..3), result.firstPage)
        assertEquals(listOf(events(4..6), events(7..8)), result.nextPages)
        assertEquals(events(1..8), result.all)
        assertEquals(listOf(1 to "sport", 2 to "sport", 3 to "sport"), script.calls)
    }

    @Test fun fallbackKeepsTheFiveSoonestEventsAndLoadsNoMore() {
        // 7 événements de la zone, dans le désordre : seuls les 5 plus proches dans le temps sont gardés, du plus proche au plus éloigné.
        val zone = listOf(5, 1, 7, 3, 2, 6, 4).map { Events(id = it, title = "e$it", metadata = EventMetadata(startsAt = Date(it * 1000L))) }
        val script = Script(mapOf((1 to "sport") to emptyList(), (1 to "") to zone))
        val result = run(script, "sport", OnboardingEventsLoader(perPage = 7, fetchPage = script::fetch))
        assertEquals(listOf(1, 2, 3, 4, 5), result.firstPage?.map { it.id })
        assertEquals(false, result.filteredByInterests)
        assertTrue(result.nextPages.isEmpty())
        assertEquals(listOf(1 to "sport", 1 to ""), script.calls)
    }

    @Test fun fallbackPutsEventsWithoutDateLast() {
        val zone = listOf(Events(id = 9, title = "sans date")) + (1..5).map { Events(id = it, title = "e$it", metadata = EventMetadata(startsAt = Date(it * 1000L))) }
        val script = Script(mapOf((1 to "sport") to emptyList(), (1 to "") to zone))
        val result = run(script, "sport", OnboardingEventsLoader(perPage = 10, fetchPage = script::fetch))
        assertEquals(listOf(1, 2, 3, 4, 5), result.firstPage?.map { it.id })
    }

    @Test fun matchingInterestsStayUnlimited() {
        val script = Script(mapOf((1 to "sport") to events(1..3), (2 to "sport") to events(4..6), (3 to "sport") to events(7..8)))
        assertEquals(8, run(script, "sport").all.size)
    }

    @Test fun incompleteFirstPageDoesNotLoadMore() {
        val script = Script(mapOf((1 to "sport") to events(1..2)))
        run(script, "sport")
        assertEquals(1, script.calls.size)
    }

    @Test fun paginationStopsOnFailure() {
        val script = Script(mapOf((1 to "sport") to events(1..3), (2 to "sport") to null))
        val result = run(script, "sport")
        assertEquals(events(1..3), result.all)
        assertEquals(2, script.calls.size)
    }

    @Test fun cancelledLoaderDeliversNothing() {
        val pending = mutableListOf<(List<Events>?) -> Unit>()
        val loader = OnboardingEventsLoader(perPage) { _, _, onResult -> pending += onResult }
        val result = Result()
        loader.load("sport", { events, _ -> result.firstPage = events }, { result.nextPages += it })
        loader.cancel()
        pending.single()(events(1..3))
        assertTrue(result.firstPage == null)
        assertEquals(1, pending.size)
    }
}
