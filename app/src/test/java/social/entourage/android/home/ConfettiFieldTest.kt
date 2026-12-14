package social.entourage.android.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfettiFieldTest {

    private val field = ConfettiField()

    @Test
    fun `chaque confetti part au-dessus de l'ecran puis tombe`() {
        field.particles.forEach { p ->
            val atEntry = field.yFraction(p, p.delaySeconds)
            assertTrue("part au-dessus de l'écran", atEntry < 0f)
            assertTrue("descend avec le temps", field.yFraction(p, p.delaySeconds + 1f) > atEntry)
        }
    }

    @Test
    fun `la pluie couvre la largeur de l'ecran avec plusieurs couleurs`() {
        val xs = field.particles.map { it.xFraction }
        assertTrue(xs.minOrNull()!! < 0.2f)
        assertTrue(xs.maxOrNull()!! > 0.8f)
        assertTrue(field.particles.map { it.color }.toSet().size >= 4)
    }

    @Test
    fun `l'animation se termine, une seule fois, apres quelques secondes`() {
        assertFalse(field.isFinished(0f))
        assertTrue(field.durationSeconds in 2f..8f)
        assertTrue(field.isFinished(field.durationSeconds))
        field.particles.forEach { assertTrue(field.yFraction(it, field.durationSeconds) >= ConfettiField.END_Y - 0.001f) }
    }

    @Test
    fun `meme graine, meme pluie`() {
        assertEquals(ConfettiField(seed = 3L).particles, ConfettiField(seed = 3L).particles)
    }
}
