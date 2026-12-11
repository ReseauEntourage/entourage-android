package social.entourage.android.afterLogin.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.FailFastRule
import social.entourage.android.home.compose.HomeHorizontalList

/**
 * Carrousels horizontaux de la home Compose (Entraide, Événements) : après un glissement horizontal, la liste
 * se cale sur le début d'une carte et ne reste jamais arrêtée au milieu d'une carte, coupée par le bord de
 * l'écran. Les cartes sont factices (290dp + 5dp de marge, comme HomeEventCard) : aucune dépendance au réseau.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class HomeHorizontalListComposeTest {

    @get:Rule(order = Int.MIN_VALUE)
    val failFastRule = FailFastRule()

    @get:Rule
    val compose = createComposeRule()

    private val listStart = 16.dp // contentPadding start de HomeHorizontalList

    private fun setCards() {
        compose.setContent {
            Box(Modifier.width(360.dp)) {
                HomeHorizontalList {
                    items(5) { index ->
                        Box(
                            Modifier
                                .testTag("card$index")
                                .padding(start = 5.dp)
                                .width(290.dp)
                                .height(100.dp),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun swipeCardsLeft(distance: Dp) {
        compose.onNodeWithTag("card0").performTouchInput {
            swipeLeft(startX = centerX, endX = centerX - distance.toPx(), durationMillis = 400)
        }
        compose.waitForIdle()
    }

    private fun assertCardAlignedOnListStart(tag: String) {
        val left = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot().left
        assertEquals("$tag doit être calée sur le début de la liste", listStart.value, left.value, 1f)
    }

    @Test
    fun aShortSwipeSettlesBackOnTheFirstCard() {
        setCards()
        swipeCardsLeft(60.dp)
        assertCardAlignedOnListStart("card0")
    }

    @Test
    fun aLongSwipeSettlesOnTheNextCard() {
        setCards()
        swipeCardsLeft(220.dp)
        assertCardAlignedOnListStart("card1")
    }
}
