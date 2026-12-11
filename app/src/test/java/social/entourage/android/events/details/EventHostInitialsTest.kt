package social.entourage.android.events.details

import org.junit.Assert.assertEquals
import org.junit.Test

/** improve-event-journey : initiales de l'organisateur quand il n'a pas de photo. */
class EventHostInitialsTest {

    @Test
    fun `prenom et initiale du nom`() {
        assertEquals("MD", EventHostInitials.of("Marie D."))
    }

    @Test
    fun `un seul mot donne une seule lettre`() {
        assertEquals("M", EventHostInitials.of("marie"))
    }

    @Test
    fun `seules les deux premieres initiales sont gardees`() {
        assertEquals("JP", EventHostInitials.of("Jean Pierre Dupont"))
    }

    @Test
    fun `nom vide ou absent`() {
        assertEquals("", EventHostInitials.of(null))
        assertEquals("", EventHostInitials.of("  "))
    }

    @Test
    fun `les accents sont conserves`() {
        assertEquals("ÉL", EventHostInitials.of("élise L."))
    }
}
