package social.entourage.android.home

import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Status
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Nombre maximal d'événements de la section « Événements à venir » de l'accueil. */
const val HOME_UPCOMING_EVENTS_MAX = 5

/** Un événement de la section « Événements à venir » ; [registered] affiche la pastille « ✓ Inscrit ». */
data class HomeUpcomingEvent(val event: Events, val registered: Boolean)

/**
 * Fusionne les deux listes de l'accueil en la liste affichée par « Événements à venir » (EN-9939) :
 * - [registered] : `users/me/outings` (première page), les événements auxquels l'utilisateur est inscrit ;
 * - [nearby] : l'appel de l'onglet Événements dans son état par défaut.
 *
 * Les événements annulés, clos ou terminés sont écartés. Les inscrits passent d'abord (par date), puis les autres
 * (par date) ; un événement présent dans les deux listes n'apparaît qu'une fois, avec la pastille « Inscrit » ;
 * au plus [max] événements sont gardés. Un événement que le back marque `member` dans la liste de l'onglet est
 * aussi un inscrit.
 */
fun homeUpcomingEvents(
    registered: List<Events>,
    nearby: List<Events>,
    now: Date = Date(),
    max: Int = HOME_UPCOMING_EVENTS_MAX,
): List<HomeUpcomingEvent> {
    val registeredUpcoming = registered.filter { it.isUpcoming(now) }
    val nearbyUpcoming = nearby.filter { it.isUpcoming(now) }

    val registeredAll = (registeredUpcoming + nearbyUpcoming.filter { it.member }).uniqueById().sortedByDate()
    val registeredIds = registeredAll.mapNotNull { it.id }.toSet()
    val others = nearbyUpcoming
        .filter { !it.member && (it.id == null || it.id !in registeredIds) }
        .uniqueById()
        .sortedByDate()

    return (registeredAll.map { HomeUpcomingEvent(it, registered = true) } +
        others.map { HomeUpcomingEvent(it, registered = false) }).take(max)
}

/**
 * Ce que la section affiche selon l'état des deux appels : `null` (section masquée) tant que l'un n'a pas répondu
 * ou si les deux ont échoué ; sinon la fusion. Un appel en échec laisse l'autre liste s'afficher seule. Une liste
 * déjà chargée reste affichée si un rafraîchissement échoue ensuite.
 */
fun homeUpcomingSection(
    registered: List<Events>?,
    registeredFailed: Boolean,
    nearby: List<Events>?,
    nearbyFailed: Boolean,
    now: Date = Date(),
): List<HomeUpcomingEvent>? {
    if ((registered == null && !registeredFailed) || (nearby == null && !nearbyFailed)) return null
    if (registered == null && nearby == null) return null
    return homeUpcomingEvents(registered.orEmpty(), nearby.orEmpty(), now)
}

/** À venir ou en cours (fin non atteinte), ni annulé ni clos. Sans date, l'événement n'est pas affichable. */
private fun Events.isUpcoming(now: Date): Boolean {
    if (status == Status.CLOSED || status == Status.CANCELLED) return false
    val end = metadata?.endsAt ?: metadata?.startsAt
    return end?.after(now) == true
}

private fun List<Events>.uniqueById(): List<Events> {
    val seen = HashSet<Int>()
    return filter { event -> event.id == null || seen.add(event.id) }
}

private fun List<Events>.sortedByDate(): List<Events> = sortedBy { (it.metadata?.startsAt ?: it.metadata?.endsAt)?.time ?: Long.MAX_VALUE }

/**
 * Date courte d'une carte : « Jeu. 11 déc. à 18 h » (« Jeu. 11 déc. à 18 h 30 » avec des minutes) en français,
 * « Thu 11 Dec, 18:00 » dans les autres langues.
 */
fun formatHomeEventDate(date: Date, locale: Locale): String {
    val text = if (locale.language == "fr") {
        val day = SimpleDateFormat("EEE d MMM", locale).format(date)
        val hour = SimpleDateFormat("H", locale).format(date)
        val minutes = SimpleDateFormat("mm", locale).format(date)
        "$day à $hour h" + if (minutes == "00") "" else " $minutes"
    } else {
        SimpleDateFormat("EEE d MMM, HH:mm", locale).format(date)
    }
    return text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}
