package social.entourage.android.events.details

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import social.entourage.android.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** improve-event-journey : blocs visibles sur la page d'un événement selon le rôle et la date. */
class EventDetailVisibilityTest {

    private val paris = TimeZone.getTimeZone("Europe/Paris")

    private fun calendar() = Calendar.getInstance(paris, Locale.FRANCE)

    private fun date(text: String): Date =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.FRANCE).apply { timeZone = paris }.parse(text)!!

    private fun blocks(role: EventViewerRole, end: Date?, now: String) =
        EventDetailVisibility.blocks(role, end, date(now), ::calendar)

    @Test
    fun `le role vient de l'inscription et de l'auteur`() {
        assertEquals(EventViewerRole.VISITOR, EventViewerRole.of(isMember = false, isOrganizer = false))
        assertEquals(EventViewerRole.PARTICIPANT, EventViewerRole.of(isMember = true, isOrganizer = false))
        assertEquals(EventViewerRole.ORGANIZER, EventViewerRole.of(isMember = true, isOrganizer = true))
        assertEquals(EventViewerRole.ORGANIZER, EventViewerRole.of(isMember = false, isOrganizer = true))
    }

    @Test
    fun `un visiteur voit la garantie, contacter et ecrire`() {
        val b = blocks(EventViewerRole.VISITOR, date("2026-12-06 17:00"), "2026-12-01 10:00")
        assertTrue(b.showsWelcomeGuarantee)
        assertTrue(b.showsContactOrganizer)
        assertTrue(b.showsWriteToOrganizer)
        assertFalse(b.showsBeforeTheEvent)
        assertTrue(b.showsGoodToKnow)
    }

    @Test
    fun `un inscrit voit Avant l'evenement a la place de la garantie`() {
        val b = blocks(EventViewerRole.PARTICIPANT, date("2026-12-06 17:00"), "2026-12-04 10:00")
        assertFalse(b.showsWelcomeGuarantee)
        // Retour d'Alex (10 décembre) : le lien de contact est dans « Avant l'événement ».
        assertTrue(b.showsContactOrganizer)
        assertTrue(b.showsWriteToOrganizer)
        assertTrue(b.showsBeforeTheEvent)
        assertTrue(b.showsGoodToKnow)
    }

    @Test
    fun `Avant l'evenement reste visible jusqu'a la fin du jour de l'evenement`() {
        val end = date("2026-12-06 17:00")
        assertTrue(blocks(EventViewerRole.PARTICIPANT, end, "2026-12-06 23:30").showsBeforeTheEvent)
        assertFalse(blocks(EventViewerRole.PARTICIPANT, end, "2026-12-07 08:00").showsBeforeTheEvent)
    }

    @Test
    fun `un inscrit ne voit plus Avant l'evenement, Bon a savoir ni se desinscrire apres l'evenement`() {
        val b = blocks(EventViewerRole.PARTICIPANT, date("2026-12-06 17:00"), "2026-12-07 08:00")
        assertFalse(b.showsBeforeTheEvent)
        assertFalse(b.showsGoodToKnow)
        assertFalse(b.showsLeave)
        assertTrue(b.showsWriteToOrganizer)
        assertTrue(blocks(EventViewerRole.PARTICIPANT, date("2026-12-06 17:00"), "2026-12-06 23:30").showsLeave)
    }

    @Test
    fun `un visiteur apres l'evenement garde la garantie et ecrire mais plus contacter ni Bon a savoir`() {
        val b = blocks(EventViewerRole.VISITOR, date("2026-12-06 17:00"), "2026-12-07 08:00")
        assertTrue(b.showsWelcomeGuarantee)
        assertTrue(b.showsWriteToOrganizer)
        assertFalse(b.showsContactOrganizer)
        assertFalse(b.showsGoodToKnow)
    }

    @Test
    fun `sans date de fin l'encart reste affiche`() {
        assertTrue(blocks(EventViewerRole.PARTICIPANT, null, "2026-12-07 08:00").showsBeforeTheEvent)
    }

    @Test
    fun `l'organisateur ne voit aucun bloc du participant`() {
        assertEquals(EventDetailBlocks(), blocks(EventViewerRole.ORGANIZER, date("2026-12-06 17:00"), "2026-12-04 10:00"))
    }

    @Test
    fun `le titre de confirmation suit le genre`() {
        assertEquals(R.string.event_joined_title_female, EventGenderWording.joinedTitleRes("female"))
        assertEquals(R.string.event_joined_title_male, EventGenderWording.joinedTitleRes("male"))
        assertEquals(R.string.event_joined_title, EventGenderWording.joinedTitleRes("secret"))
        assertEquals(R.string.event_joined_title, EventGenderWording.joinedTitleRes(null))
        assertEquals(R.string.event_joined_title, EventGenderWording.joinedTitleRes("autre"))
    }
}
