package social.entourage.android.suggestion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * EN-9938 : les titres « Une idée de rencontre pour vous » et « D'autres occasions de se retrouver » ne
 * s'affichent jamais seuls. Sans carte à montrer (rien à proposer, type inconnu, erreur sans donnée), la zone
 * entière est masquée ; seul le chargement en cours montre le titre avec un squelette.
 */
class SuggestionZonesVisibilityTest {

    private fun suggestion(typeKey: String = "outing") =
        NextStepSuggestion(id = "s", typeKey = typeKey, title = "t", cta = SuggestionCta.JOIN)

    private fun access(id: String, typeKey: String) = ExplorerAccess(id, typeKey, "label", tab = ExplorerTab.EVENTS)

    @Test
    fun emptyPayloadHidesBothTitles() {
        val state = SuggestionUiState(loading = false, payload = SuggestionPayload())
        assertEquals(HeroUi.Hidden, state.toHeroUi())
        assertEquals(ExplorerUi.Hidden, state.toExplorerUi())
    }

    @Test
    fun errorWithoutDataHidesBothTitles() {
        val state = SuggestionUiState(loading = false, payload = null)
        assertEquals(HeroUi.Hidden, state.toHeroUi())
        assertEquals(ExplorerUi.Hidden, state.toExplorerUi())
    }

    @Test
    fun unknownTypesHaveNoCardSoNoTitle() {
        val state = SuggestionUiState(
            loading = false,
            payload = SuggestionPayload(hero = suggestion("hologram"), explorer = listOf(access("a", "hologram"))),
        )
        assertEquals(HeroUi.Hidden, state.toHeroUi())
        assertEquals(ExplorerUi.Hidden, state.toExplorerUi())
    }

    @Test
    fun cardsAreShownWhenThereIsSomethingToPropose() {
        val state = SuggestionUiState(
            loading = false,
            payload = SuggestionPayload(
                hero = suggestion(),
                explorer = listOf(access("a", "hologram"), access("b", "outing")),
            ),
        )
        assertTrue(state.toHeroUi() is HeroUi.Ready)
        assertEquals(listOf("b"), (state.toExplorerUi() as ExplorerUi.Ready).accesses.map { it.id })
    }

    @Test
    fun firstLoadShowsSkeletonOnly() {
        val state = SuggestionUiState(loading = true, payload = null)
        assertEquals(HeroUi.Loading, state.toHeroUi())
        assertEquals(ExplorerUi.Loading, state.toExplorerUi())
    }
}
