package social.entourage.android.enhanced_onboarding

import social.entourage.android.api.model.Events

/**
 * Chargement des événements de l'écran de fin d'onboarding (EN-9894) :
 * 1. première page filtrée par les centres d'intérêt choisis ;
 * 2. si elle est vide, repli sur la zone de l'utilisateur sans filtre d'intérêts : seuls les [FALLBACK_LIMIT] événements
 *    les plus proches dans le temps sont gardés, sans page suivante ;
 * 3. avec des intérêts qui correspondent (ou sans intérêts), les pages suivantes sont chargées une à une jusqu'à une
 *    page incomplète, sans limite de nombre.
 *
 * `fetchPage(page, interests, onResult)` appelle `onResult(null)` en cas d'échec réseau.
 */
class OnboardingEventsLoader(
    private val perPage: Int,
    private val fetchPage: (page: Int, interests: String, onResult: (List<Events>?) -> Unit) -> Unit,
) {
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    /**
     * `onFirstPage` est appelé une seule fois (liste vide = aucun événement) ; son second argument vaut `false` quand la liste
     * vient du repli sans filtre d'intérêts. `onNextPage` est appelé pour chaque page suivante non vide.
     */
    fun load(interests: String, onFirstPage: (List<Events>, filteredByInterests: Boolean) -> Unit, onNextPage: (List<Events>) -> Unit) {
        fetchPage(FIRST_PAGE, interests) { filtered ->
            if (cancelled) return@fetchPage
            if (!filtered.isNullOrEmpty() || interests.isBlank()) {
                deliverFirstPage(filtered.orEmpty(), interests, onFirstPage, onNextPage)
            } else {
                fetchPage(FIRST_PAGE, "") { zone ->
                    if (!cancelled) onFirstPage(soonest(zone.orEmpty()), false)
                }
            }
        }
    }

    /** Repli : les [FALLBACK_LIMIT] événements les plus proches dans le temps (sans date en dernier). */
    private fun soonest(events: List<Events>): List<Events> =
        events.sortedWith(compareBy(nullsLast()) { it.metadata?.startsAt }).take(FALLBACK_LIMIT)

    private fun deliverFirstPage(
        events: List<Events>,
        interests: String,
        onFirstPage: (List<Events>, Boolean) -> Unit,
        onNextPage: (List<Events>) -> Unit,
    ) {
        onFirstPage(events, interests.isNotBlank())
        if (events.size >= perPage) loadNextPage(FIRST_PAGE + 1, interests, onNextPage)
    }

    private fun loadNextPage(page: Int, interests: String, onNextPage: (List<Events>) -> Unit) {
        fetchPage(page, interests) { events ->
            if (cancelled) return@fetchPage
            val list = events.orEmpty()
            if (list.isNotEmpty()) onNextPage(list)
            if (list.size >= perPage) loadNextPage(page + 1, interests, onNextPage)
        }
    }

    private companion object {
        const val FIRST_PAGE = 1
        const val FALLBACK_LIMIT = 5
    }
}
