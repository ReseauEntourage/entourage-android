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
    fun `chaque confetti retombe du haut trois fois puis la pluie s'arrete`() {
        assertEquals(3, field.repeats)
        field.particles.forEach { p ->
            val period = field.periodSeconds(p)
            assertTrue("une chute dure quelques secondes", period in 1f..8f)
            // Après une chute complète il repart du haut, deux fois
            for (pass in 1..2) {
                val justBefore = field.yFraction(p, p.delaySeconds + period * pass - 0.01f)
                val justAfter = field.yFraction(p, p.delaySeconds + period * pass + 0.01f)
                assertTrue("repart du haut au passage $pass", justAfter < justBefore)
            }
            // Après le troisième passage il reste hors de l'écran
            assertEquals(ConfettiField.END_Y, field.yFraction(p, p.delaySeconds + period * 3 + 0.01f), 0.001f)
            assertEquals(ConfettiField.END_Y, field.yFraction(p, 60f), 0.001f)
        }
        assertTrue("la pluie dure quelques secondes", field.totalSeconds in 3f..30f)
    }

    @Test
    fun `meme graine, meme pluie`() {
        assertEquals(ConfettiField(seed = 3L).particles, ConfettiField(seed = 3L).particles)
    }
}
