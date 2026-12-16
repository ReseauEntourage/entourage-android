package social.entourage.android.beforeLogin

import android.graphics.Rect
import android.view.View
import android.widget.ImageView
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.swipeLeft
import androidx.test.espresso.action.ViewActions.swipeRight
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.R
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.onboarding.pre_onboarding.PreOnboardingStartActivity
import timber.log.Timber
import kotlin.math.abs

/**
 * Scénario E2E et test d'intégration du carrousel de pré-onboarding (PreOnboardingStartActivity).
 *
 * Couvre :
 * - La navigation par boutons (Suivant / Précédent) et par swipe (avec support RTL)
 * - Le calage du PagerSnapHelper : alignement parfait de la page, position du dot actif, titre et visibilité des boutons
 * - La possibilité de passer (skip) le pré-onboarding depuis n'importe quelle page
 * - Les invariants de mise en page (hauteur bornée à [180dp, 350dp], absence de chevauchement entre éléments,
 *   centrage des dots), valables aussi bien sur smartphone que sur écran pliable (Fold).
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class PreOnboardingTest : EntourageTestBeforeLogin() {

    private lateinit var screenshot: E2EScreenshot

    @get:Rule
    val activityRule = ActivityScenarioRule(PreOnboardingStartActivity::class.java)

    private val pageTitles = intArrayOf(R.string.intro_title_1, R.string.intro_title_2, R.string.intro_title_3)

    @Before
    fun setUp() {
        var windowLabel = ""
        activityRule.scenario.onActivity { activity ->
            super.setUp(activity)
            val config = activity.resources.configuration
            windowLabel = "${config.screenWidthDp}x${config.screenHeightDp}dp"
            Timber.tag("E2E").i("PreOnboarding window: $windowLabel")
        }
        screenshot = E2EScreenshot("pre_onboarding_$windowLabel")
    }

    @Test
    fun skipPreOnboardingDepuisPage1() {
        checkPage(0)
        onView(withId(R.id.ui_button_connect)).perform(click())

        checkSignupAndLoginButtonsExist()
        screenshot.shoot("skip_pre_onboarding_page_1")
    }

    @Test
    fun skipPreOnboardingDepuisPage2() {
        checkPage(0)
        onView(withId(R.id.ui_button_next)).perform(click())
        waitForPagerIdle()
        checkPage(1)

        onView(withId(R.id.ui_button_connect)).perform(click())

        checkSignupAndLoginButtonsExist()
        screenshot.shoot("skip_pre_onboarding_page_2")
    }

    @Test
    fun navigationParBoutonsSuivantPrecedent() {
        checkPage(0)
        screenshot.shoot("page_1")

        onView(withId(R.id.ui_button_next)).perform(click())
        waitForPagerIdle()
        checkPage(1)
        screenshot.shoot("suivant_page_2")

        onView(withId(R.id.ui_button_next)).perform(click())
        waitForPagerIdle()
        checkPage(2)
        screenshot.shoot("suivant_page_3")

        onView(withId(R.id.ui_button_previous)).perform(click())
        waitForPagerIdle()
        checkPage(1)
        screenshot.shoot("precedent_page_2")

        onView(withId(R.id.ui_button_previous)).perform(click())
        waitForPagerIdle()
        checkPage(0)
        screenshot.shoot("precedent_page_1")
    }

    @Test
    fun navigationParSwipe() {
        checkPage(0)
        screenshot.shoot("page_1")

        swipeToNext()
        checkPage(1)
        screenshot.shoot("swipe_page_2")

        swipeToNext()
        checkPage(2)
        screenshot.shoot("swipe_page_3")

        // Déjà sur la dernière page : un swipe supplémentaire ne doit rien casser
        swipeToNext()
        checkPage(2)
        screenshot.shoot("swipe_au_dela_de_la_derniere_page")

        swipeToPrevious()
        checkPage(1)
        screenshot.shoot("swipe_retour_page_2")

        swipeToPrevious()
        checkPage(0)
        screenshot.shoot("swipe_retour_page_1")

        // Déjà sur la première page : un swipe arrière ne doit rien casser
        swipeToPrevious()
        checkPage(0)
        screenshot.shoot("swipe_avant_la_premiere_page")
    }

    @Test
    fun navigationMixteSwipeEtBoutons() {
        swipeToNext()
        checkPage(1)

        onView(withId(R.id.ui_button_next)).perform(click())
        waitForPagerIdle()
        checkPage(2)
        screenshot.shoot("swipe_puis_suivant_page_3")

        swipeToPrevious()
        checkPage(1)

        onView(withId(R.id.ui_button_previous)).perform(click())
        waitForPagerIdle()
        checkPage(0)
        screenshot.shoot("swipe_puis_precedent_page_1")
    }

    @Test
    fun suivantSurLaDernierePageOuvreLeChoixConnexion() {
        onView(withId(R.id.ui_button_next)).perform(click())
        waitForPagerIdle()
        onView(withId(R.id.ui_button_next)).perform(click())
        waitForPagerIdle()
        checkPage(2)

        onView(withId(R.id.ui_button_next)).perform(click())
        checkSignupAndLoginButtonsExist()
        screenshot.shoot("choix_connexion")
    }

    // --- Navigation ---------------------------------------------------------------------------

    private fun isRtl(): Boolean {
        var rtl = false
        activityRule.scenario.onActivity { activity ->
            rtl = activity.findViewById<View>(R.id.ui_recyclerView).layoutDirection == View.LAYOUT_DIRECTION_RTL
        }
        return rtl
    }

    private fun swipeToNext() {
        onView(withId(R.id.ui_recyclerView)).perform(if (isRtl()) swipeRight() else swipeLeft())
        waitForPagerIdle()
    }

    private fun swipeToPrevious() {
        onView(withId(R.id.ui_recyclerView)).perform(if (isRtl()) swipeLeft() else swipeRight())
        waitForPagerIdle()
    }

    /** smoothScrollToPosition / fling + snap s'exécutent sur plusieurs frames : on attend l'arrêt. */
    private fun waitForPagerIdle(timeoutMs: Long = 3_000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            var idle = false
            activityRule.scenario.onActivity { activity ->
                idle = activity.findViewById<RecyclerView>(R.id.ui_recyclerView).scrollState ==
                    RecyclerView.SCROLL_STATE_IDLE
            }
            if (idle) {
                Thread.sleep(100)
                return
            }
            Thread.sleep(50)
        }
        fail("Le carrousel ne s'est pas stabilisé après ${timeoutMs}ms")
    }

    // --- Assertions ---------------------------------------------------------------------------

    private fun checkPage(expected: Int) {
        onView(withId(R.id.ui_tv_title)).check(matches(withText(pageTitles[expected])))

        activityRule.scenario.onActivity { activity ->
            assertEquals("currentDotPosition", expected, activity.currentDotPosition)

            val recyclerView = activity.findViewById<RecyclerView>(R.id.ui_recyclerView)
            val layoutManager = recyclerView.layoutManager as LinearLayoutManager

            val page = layoutManager.findViewByPosition(expected)
                ?: throw AssertionError("Page $expected non affichée dans le carrousel")
            assertTrue(
                "Page $expected mal alignée (left=${page.left}, width=${page.width}, rv=${recyclerView.width})",
                (abs(page.left - recyclerView.paddingLeft) <= 1) &&
                    (abs(page.width - (recyclerView.width - recyclerView.paddingLeft - recyclerView.paddingRight)) <= 1),
            )
            assertEquals(expected, layoutManager.findFirstCompletelyVisibleItemPosition())

            val selected = AppCompatResources.getDrawable(activity, R.drawable.start_carousel_dot_selected)!!.constantState
            listOf(R.id.ui_iv_dot1, R.id.ui_iv_dot2, R.id.ui_iv_dot3).forEachIndexed { index, dotId ->
                val dot = activity.findViewById<ImageView>(dotId)
                assertEquals(
                    "Dot ${index + 1} sélectionné=${index == expected} attendu pour la page $expected",
                    index == expected,
                    dot.drawable?.constantState == selected
                )
            }

            val logo = activity.findViewById<View>(R.id.ui_logo)
            val previous = activity.findViewById<View>(R.id.ui_button_previous)
            val connect = activity.findViewById<View>(R.id.ui_button_connect)
            assertEquals("Logo visible uniquement sur la page 1", expected == 0, logo.visibility == View.VISIBLE)
            assertEquals("Précédent masqué sur la page 1", expected != 0, previous.visibility == View.VISIBLE)
            assertEquals("Passer masqué sur la page 3", expected != 2, connect.visibility == View.VISIBLE)

            checkLayoutInvariants(activity)
        }
    }

    private fun checkSignupAndLoginButtonsExist() {
        onView(withId(R.id.ui_button_signup)).check(matches(isDisplayed()))
        onView(withId(R.id.ui_button_login)).check(matches(isDisplayed()))
    }

    /**
     * Invariants de mise en page du carrousel, valables sur téléphone comme sur Fold
     * (écran externe étroit ou écran interne déplié).
     */
    private fun checkLayoutInvariants(activity: PreOnboardingStartActivity) {
        val density = activity.resources.displayMetrics.density
        val recyclerView = activity.findViewById<View>(R.id.ui_recyclerView)
        val heightDp = recyclerView.height / density
        val window = activity.resources.configuration.let { "${it.screenWidthDp}x${it.screenHeightDp}dp" }

        assertTrue(
            "Hauteur du carrousel hors bornes [180dp, 350dp] : ${heightDp}dp (fenêtre $window)",
            heightDp >= 180f - 1 && heightDp <= 350f + 1
        )

        val root = activity.findViewById<View>(android.R.id.content)
        val rootRect = root.screenRect()
        val carousel = recyclerView.screenRect()
        val title = activity.findViewById<View>(R.id.ui_tv_title).screenRect()
        val description = activity.findViewById<View>(R.id.ui_tv_description).screenRect()
        val dots = activity.findViewById<View>(R.id.login_slideshow_indicator_layout).screenRect()
        val next = activity.findViewById<View>(R.id.ui_button_next).screenRect()

        assertTrue("Titre sous le carrousel ($window)", title.top >= carousel.bottom - 1)
        assertTrue("Description sous le titre ($window)", description.top >= title.bottom - 1)
        assertTrue("Dots sous la description ($window)", dots.top >= description.bottom - 1)
        assertTrue("Bouton Suivant sous les dots ($window)", next.top >= dots.bottom - 1)

        listOf("carrousel" to carousel, "titre" to title, "description" to description, "dots" to dots, "suivant" to next)
            .forEach { (name, rect) ->
                assertTrue("$name hors de la fenêtre $window : $rect vs $rootRect", rootRect.contains(rect))
                assertTrue("$name de taille nulle ($window)", rect.width() > 0 && rect.height() > 0)
            }

        assertTrue(
            "Dots non centrés ($window) : ${dots.centerX()} vs ${rootRect.centerX()}",
            abs(dots.centerX() - rootRect.centerX()) <= 2 * density
        )
    }

    private fun View.screenRect(): Rect {
        val location = IntArray(2)
        getLocationOnScreen(location)
        return Rect(location[0], location[1], location[0] + width, location[1] + height)
    }
}
