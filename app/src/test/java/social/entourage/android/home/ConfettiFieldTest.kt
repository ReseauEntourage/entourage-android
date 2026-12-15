package social.entourage.android.home

import org.junit.Assert.assertEquals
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
    fun `chaque confetti tombe une fois puis la pluie s'arrete`() {
        assertEquals(1, field.repeats)
        field.particles.forEach { p ->
            val period = field.periodSeconds(p)
            assertTrue("une chute dure quelques secondes", period in 1f..8f)
            // Après son unique chute le confetti reste hors de l'écran
            assertEquals(ConfettiField.END_Y, field.yFraction(p, p.delaySeconds + period + 0.01f), 0.001f)
            assertEquals(ConfettiField.END_Y, field.yFraction(p, 60f), 0.001f)
        }
        assertTrue("la pluie dure quelques secondes", field.totalSeconds in 1f..15f)
    }

    @Test
    fun `plusieurs passages repartent du haut`() {
        val multi = ConfettiField(repeats = 3)
        multi.particles.forEach { p ->
            val period = multi.periodSeconds(p)
            for (pass in 1..2) {
                val justBefore = multi.yFraction(p, p.delaySeconds + period * pass - 0.01f)
                val justAfter = multi.yFraction(p, p.delaySeconds + period * pass + 0.01f)
                assertTrue("repart du haut au passage $pass", justAfter < justBefore)
            }
        }
    }

    @Test
    fun `meme graine, meme pluie`() {
        assertEquals(ConfettiField(seed = 3L).particles, ConfettiField(seed = 3L).particles)
    }
}
