package social.entourage.android.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import social.entourage.android.api.model.EventMetadata
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Status
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** EN-9939 : fusion des événements inscrits et proches de la section « Événements à venir » de l'accueil. */
class HomeUpcomingEventsTest {

    private val now = Date(1_800_000_000_000L)
    private fun inHours(h: Int) = Date(now.time + h * 3_600_000L)

    private fun event(
        id: Int?,
        startsInHours: Int,
        status: Status? = Status.OPEN,
        member: Boolean = false,
        endsInHours: Int? = null,
    ) = Events(
        id = id,
        title = "Événement $id",
        status = status,
        member = member,
        metadata = EventMetadata(startsAt = inHours(startsInHours), endsAt = endsInHours?.let { inHours(it) }),
    )

    private fun ids(list: List<HomeUpcomingEvent>) = list.map { it.event.id }

    @Test
    fun `les inscrits passent avant les proches puis chacun par date`() {
        val registered = listOf(event(1, 30), event(2, 10))
        val nearby = listOf(event(3, 5), event(4, 20))
        val result = homeUpcomingEvents(registered, nearby, now)
        assertEquals(listOf(2, 1, 3, 4), ids(result))
        assertEquals(listOf(true, true, false, false), result.map { it.registered })
    }

    @Test
    fun `un evenement present dans les deux listes n'apparait qu'une fois en inscrit`() {
        val registered = listOf(event(1, 10))
        val nearby = listOf(event(1, 10), event(2, 12))
        val result = homeUpcomingEvents(registered, nearby, now)
        assertEquals(listOf(1, 2), ids(result))
        assertEquals(listOf(true, false), result.map { it.registered })
    }

    @Test
    fun `un evenement marque membre dans la liste de l'onglet compte comme inscrit`() {
        val result = homeUpcomingEvents(emptyList(), listOf(event(1, 30), event(2, 10, member = true)), now)
        assertEquals(listOf(2, 1), ids(result))
        assertEquals(listOf(true, false), result.map { it.registered })
    }

    @Test
    fun `plus de 5 evenements gardent 5 avec les inscrits en premier`() {
        val registered = (1..3).map { event(it, 50 + it) }
        val nearby = (10..16).map { event(it, it) } // plus proches dans le temps, mais non inscrits
        val result = homeUpcomingEvents(registered, nearby, now)
        assertEquals(5, result.size)
        assertEquals(listOf(1, 2, 3, 10, 11), ids(result))
    }

    @Test
    fun `sept inscrits seulement gardent les cinq premiers par date`() {
        val registered = (1..7).map { event(it, 100 - it) } // le 7 est le plus proche
        assertEquals(listOf(7, 6, 5, 4, 3), ids(homeUpcomingEvents(registered, emptyList(), now)))
    }

    @Test
    fun `les evenements annules clos ou termines sont ecartes`() {
        val registered = listOf(event(1, 10, status = Status.CANCELLED), event(2, -5), event(3, 11))
        val nearby = listOf(event(4, 12, status = Status.CLOSED), event(5, 13))
        assertEquals(listOf(3, 5), ids(homeUpcomingEvents(registered, nearby, now)))
    }

    @Test
    fun `un evenement commence mais pas fini est encore a venir`() {
        val running = event(1, startsInHours = -1, endsInHours = 2)
        assertEquals(listOf(1), ids(homeUpcomingEvents(listOf(running), emptyList(), now)))
    }

    @Test
    fun `un evenement sans date n'est pas affiche`() {
        val noDate = Events(id = 9, title = "Sans date", status = Status.OPEN, metadata = EventMetadata())
        assertTrue(homeUpcomingEvents(listOf(noDate), listOf(noDate), now).isEmpty())
    }

    @Test
    fun `aucun evenement donne une liste vide donc l'etat vide`() {
        assertTrue(homeUpcomingEvents(emptyList(), emptyList(), now).isEmpty())
    }

    @Test
    fun `si l'appel de l'onglet a echoue les inscrits s'affichent seuls`() {
        // L'appel en échec est représenté par une liste vide : la fusion ne dépend pas de lui.
        val result = homeUpcomingEvents(listOf(event(1, 10), event(2, 20)), emptyList(), now)
        assertEquals(listOf(1, 2), ids(result))
        assertTrue(result.all { it.registered })
    }

    @Test
    fun `si l'appel des inscriptions a echoue les proches s'affichent seuls sans pastille`() {
        val result = homeUpcomingEvents(emptyList(), listOf(event(1, 10), event(2, 20)), now)
        assertEquals(listOf(1, 2), ids(result))
        assertFalse(result.any { it.registered })
    }

    @Test
    fun `la section reste masquee tant qu'un des deux appels n'a pas repondu`() {
        assertEquals(null, homeUpcomingSection(null, false, null, false, now))
        assertEquals(null, homeUpcomingSection(listOf(event(1, 10)), false, null, false, now))
        assertEquals(null, homeUpcomingSection(null, false, listOf(event(1, 10)), false, now))
    }

    @Test
    fun `l'appel de l'onglet en echec laisse les inscrits s'afficher`() {
        val result = homeUpcomingSection(listOf(event(1, 10)), false, null, true, now)
        assertEquals(listOf(1), ids(result!!))
    }

    @Test
    fun `l'appel des inscriptions en echec laisse les proches s'afficher`() {
        val result = homeUpcomingSection(null, true, listOf(event(2, 10)), false, now)
        assertEquals(listOf(2), ids(result!!))
        assertFalse(result.single().registered)
    }

    @Test
    fun `les deux appels en echec masquent la section`() {
        assertEquals(null, homeUpcomingSection(null, true, null, true, now))
    }

    @Test
    fun `les deux appels reussis sans evenement donnent l'etat vide`() {
        assertEquals(emptyList<HomeUpcomingEvent>(), homeUpcomingSection(emptyList(), false, emptyList(), false, now))
    }

    @Test
    fun `une liste deja chargee reste affichee si un rafraichissement echoue ensuite`() {
        val result = homeUpcomingSection(listOf(event(1, 10)), true, listOf(event(2, 12)), true, now)
        assertEquals(listOf(1, 2), ids(result!!))
    }

    @Test
    fun `la date courte francaise est Jeu 11 dec a 18 h`() {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply { clear(); set(2025, Calendar.DECEMBER, 11, 18, 0) }
        assertEquals("Jeu. 11 déc. à 18 h", formatHomeEventDate(cal.time, Locale.FRANCE))
        cal.set(Calendar.MINUTE, 30)
        assertEquals("Jeu. 11 déc. à 18 h 30", formatHomeEventDate(cal.time, Locale.FRANCE))
        cal.set(Calendar.HOUR_OF_DAY, 9)
        cal.set(Calendar.MINUTE, 0)
        assertEquals("Jeu. 11 déc. à 9 h", formatHomeEventDate(cal.time, Locale.FRANCE))
    }
}
