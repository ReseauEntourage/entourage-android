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
    fun `la pluie ne s'arrete jamais, chaque confetti retombe du haut`() {
        field.particles.forEach { p ->
            val period = field.periodSeconds(p)
            assertTrue("une chute dure quelques secondes", period in 1f..8f)
            // Une minute plus tard, le confetti est toujours dans le cycle de chute
            val y = field.yFraction(p, 60f)
            assertTrue(y >= ConfettiField.START_Y - 0.001f && y <= ConfettiField.END_Y + 0.001f)
            // Après une chute complète il repart du haut
            val justBefore = field.yFraction(p, p.delaySeconds + period - 0.01f)
            val justAfter = field.yFraction(p, p.delaySeconds + period + 0.01f)
            assertTrue("repart du haut", justAfter < justBefore)
        }
    }

    @Test
    fun `meme graine, meme pluie`() {
        assertEquals(ConfettiField(seed = 3L).particles, ConfettiField(seed = 3L).particles)
    }
}
