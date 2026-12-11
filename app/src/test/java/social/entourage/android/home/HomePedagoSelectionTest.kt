package social.entourage.android.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import social.entourage.android.api.model.Pedago

/** EN-9940 : la section « Contenus à découvrir » garde les 3 premiers contenus non lus, dans l'ordre de la liste. */
class HomePedagoSelectionTest {

    private fun pedago(id: Int, watched: Boolean?) = Pedago(id = id, watched = watched)

    @Test
    fun `plus de 3 contenus non lus gardent les 3 premiers dans l'ordre`() {
        val all = (1..5).map { pedago(it, watched = false) }
        assertEquals(listOf(1, 2, 3), homePedagosToDiscover(all).map { it.id })
    }

    @Test
    fun `moins de 3 contenus affichent ceux qui existent`() {
        val all = listOf(pedago(1, false), pedago(2, false))
        assertEquals(listOf(1, 2), homePedagosToDiscover(all).map { it.id })
    }

    @Test
    fun `aucun contenu non lu donne une liste vide donc une section masquee`() {
        val all = listOf(pedago(1, true), pedago(2, true))
        assertTrue(homePedagosToDiscover(all).isEmpty())
        assertTrue(homePedagosToDiscover(emptyList()).isEmpty())
    }

    @Test
    fun `les contenus lus sont sautes sans consommer les 3 places`() {
        val all = listOf(pedago(1, true), pedago(2, false), pedago(3, true), pedago(4, false), pedago(5, false), pedago(6, false))
        assertEquals(listOf(2, 4, 5), homePedagosToDiscover(all).map { it.id })
    }

    @Test
    fun `un contenu dont l'etat de lecture est inconnu n'est pas propose`() {
        assertTrue(homePedagosToDiscover(listOf(pedago(1, null))).isEmpty())
    }
}
