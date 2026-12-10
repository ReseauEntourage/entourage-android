package social.entourage.android.afterLogin

import android.Manifest
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import social.entourage.android.grantPermissionsRule
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import social.entourage.android.MainActivity
import social.entourage.android.R
import social.entourage.android.e2e.E2EScreenshot

@RunWith(AndroidJUnit4::class)
class MainActivityTest : EntourageTestAfterLogin() {

    private val screenshot = E2EScreenshot("main_activity")

    private val permissionRule = grantPermissionsRule(
        Manifest.permission.POST_NOTIFICATIONS
    )

    // La home est en Compose : son titre n'est pas un TextView, Espresso ne le voit pas.
    private val composeRule = createEmptyComposeRule()

    @get:Rule
    val chain: RuleChain = RuleChain
        .outerRule(permissionRule)
        .around(composeRule)

    @Before
    fun customSetUp() {
        super.setUp(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun testSimpleStartActivity() {
        checkUserIsLoggedIn()
        ActivityScenario.launch(MainActivity::class.java).use {
            checkNoOnboarding()
            myTakeSnapshot(this::class.java.simpleName)
            screenshot.shoot("accueil_main_activity")
            val title = ApplicationProvider.getApplicationContext<Context>().getString(R.string.home_title)
            composeRule.waitUntil(HOME_TIMEOUT_MS) {
                composeRule.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodesWithText(title)[0].assertIsDisplayed()
        }
    }

    /** EN-9898 : Accueil | Entraide | Événements | Discussions | Groupes. */
    @Test
    fun testBottomNavigationOrder() {
        checkUserIsLoggedIn()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            checkNoOnboarding()
            var ids = emptyList<Int>()
            scenario.onActivity { activity ->
                val menu = activity.findViewById<BottomNavigationView>(R.id.nav_view).menu
                ids = (0 until menu.size()).map { menu.getItem(it).itemId }
            }
            assertEquals(
                listOf(
                    R.id.navigation_home,
                    R.id.navigation_donations,
                    R.id.navigation_events,
                    R.id.navigation_messages,
                    R.id.navigation_groups,
                ),
                ids
            )
        }
    }

    private companion object {
        const val HOME_TIMEOUT_MS = 20_000L
    }
}
