package social.entourage.android.e2e

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.PerformException
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.api.model.EventMetadata
import social.entourage.android.api.model.Events
import social.entourage.android.enhanced_onboarding.EnhancedOnboarding
import social.entourage.android.enhanced_onboarding.InterestForAdapter
import social.entourage.android.enhanced_onboarding.OnboardingViewModel
import social.entourage.android.enhanced_onboarding.fragments.OnboardingCongratsFragment
import java.util.Date

/**
 * Scénarios E2E de l'onboarding amélioré (`EnhancedOnboarding`) : parcours d'inscription
 * (EN-9895) et écran de fin `outings` (EN-9894, EN-9896).
 *
 * Ces tests se connectent au compte de test staging mais ne modifient JAMAIS le compte :
 *  - le parcours s'arrête avant l'écran de fin ; aucun bouton « Plus tard » / « Configurer plus
 *    tard » / principal de l'écran de fin n'est cliqué, ce sont eux (et le retour arrière depuis la
 *    première étape) qui déclenchent `registerAndQuit` -> PATCH du profil ;
 *  - l'utilisateur du ViewModel est remplacé par `null` juste après le lancement : les listes
 *    (intérêts, catégories, involvements) sont alors vides et le profil (riverain / précaire /
 *    association) ne dépend plus du compte, mais uniquement des réglages posés par le test ;
 *  - les événements de l'écran de fin sont simulés (`OnboardingCongratsFragment.eventsPageFetcherOverride`) :
 *    le résultat ne dépend pas des données de staging.
 * Le test saute (Assume) si le compte est un compte association : l'activité le détecte à son
 * lancement et le parcours serait alors celui de l'association.
 *
 * Ne pas ajouter de clic sur les boutons de l'écran de fin sans intercepter `userRequest.updateUser`.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class EnhancedOnboardingScenarioTest : EntourageTestAfterLogin() {

    private val journeyShots = E2EScreenshot("onboarding_ameliore_parcours")
    private val endShots = E2EScreenshot("onboarding_ameliore_fin")

    // Les cartes d'événements sont du Compose dans un ComposeView de l'écran de fin
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private var scenario: ActivityScenario<EnhancedOnboarding>? = null
    private var savedPreference: String? = null
    private var savedAssociationFlag: Boolean? = null

    private fun string(@StringRes id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Before
    fun setUp() {
        super.setUp(InstrumentationRegistry.getInstrumentation().targetContext)
        savedPreference = EnhancedOnboarding.preference
        savedAssociationFlag = EnhancedOnboarding.isAssociationFromSummary
        EnhancedOnboarding.isFromSettingsinterest = false
        EnhancedOnboarding.isFromSettingsDisponibility = false
        EnhancedOnboarding.isFromSettingsWishes = false
        EnhancedOnboarding.isFromSettingsActionCategorie = false
    }

    @After
    override fun tearDown() {
        scenario?.close()
        scenario = null
        OnboardingCongratsFragment.eventsPageFetcherOverride = null
        EnhancedOnboarding.preference = savedPreference
        EnhancedOnboarding.isAssociationFromSummary = savedAssociationFlag
        super.tearDown()
    }

    // ------------------------------------------------------------ parcours d'inscription (EN-9895)

    @Test
    fun parcoursRiverainEtRetourArriereEtapeParEtape() {
        launchOnboarding()

        // Étape 1 : présentation, pas de bouton retour
        waitForView(R.id.button_start)
        onView(withId(R.id.btn_back)).check(matches(not(isDisplayed())))
        assertEquals(1, currentStep())
        journeyShots.shoot("etape_1_presentation")

        // Étape 2 : centres d'intérêt arrivent juste après la présentation
        clickNext(R.id.button_start)
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_interest_title))) }
        onView(withId(R.id.btn_back)).check(matches(isDisplayed()))
        assertEquals(3, currentStep())
        journeyShots.shoot("etape_2_interets")

        // Étape 3 : catégories d'entraide, titre « riverain »
        clickNext(R.id.button_start)
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_category_title_neighbour))) }
        onView(withId(R.id.tv_description)).check(matches(withText(R.string.onboarding_category_content)))
        assertEquals(4, currentStep())
        journeyShots.shoot("etape_3_categories_riverain")

        // Étape 4 : involvements, après les catégories
        clickNext(R.id.button_start)
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_action_wish_title))) }
        assertEquals(2, currentStep())
        journeyShots.shoot("etape_4_involvements")

        // Étape 5 : disponibilités, dernière étape avant l'écran de fin (on s'arrête ici)
        clickNext(R.id.button_start)
        eventually {
            onView(withId(R.id.tv_title)).check(matches(withText(R.string.enhanced_onboarding_time_disponibility_title)))
        }
        assertEquals(5, currentStep())
        journeyShots.shoot("etape_5_disponibilites")

        // Retour arrière étape par étape : disponibilités -> involvements -> catégories -> intérêts -> présentation
        onView(withId(R.id.btn_back)).perform(click())
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_action_wish_title))) }
        assertEquals(2, currentStep())

        onView(withId(R.id.btn_back)).perform(click())
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_category_title_neighbour))) }
        assertEquals(4, currentStep())
        journeyShots.shoot("retour_categories")

        onView(withId(R.id.btn_back)).perform(click())
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_interest_title))) }
        assertEquals(3, currentStep())

        // Dernier retour : présentation (le bouton retour n'y est plus affiché : il ne faut pas
        // cliquer dessus à cette étape, ce serait un `registerAndQuit`)
        onView(withId(R.id.btn_back)).perform(click())
        eventually { onView(withId(R.id.btn_back)).check(matches(not(isDisplayed()))) }
        onView(withId(R.id.button_start)).check(matches(isDisplayed()))
        assertEquals(1, currentStep())
        journeyShots.shoot("retour_presentation")
    }

    @Test
    fun titreDesCategoriesPourUnProfilQuiSollicite() {
        // Préférence « contribution » : profil précaire
        launchOnboarding(preference = "contribution")

        waitForView(R.id.button_start)
        clickNext(R.id.button_start)
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_interest_title))) }
        clickNext(R.id.button_start)

        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_category_title_alone))) }
        onView(withId(R.id.tv_description)).check(matches(withText(R.string.onboarding_category_content)))
        journeyShots.shoot("etape_3_categories_precaire")
    }

    @Test
    fun parcoursAssociationInchange() {
        // Association : involvements -> intérêts -> fin (pas de catégories ni de disponibilités).
        // On s'arrête aux intérêts : l'étape suivante enregistre le profil (register) pour l'association.
        launchOnboarding(association = true)

        waitForView(R.id.button_start)
        assertEquals(1, currentStep())
        clickNext(R.id.button_start)
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.enhanced_onboarding_asso_wishes_title))) }
        assertEquals(2, currentStep())
        journeyShots.shoot("asso_etape_involvements")

        clickNext(R.id.button_start)
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_interest_title))) }
        assertEquals(3, currentStep())
        journeyShots.shoot("asso_etape_interets")

        onView(withId(R.id.btn_back)).perform(click())
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.enhanced_onboarding_asso_wishes_title))) }
        assertEquals(2, currentStep())
    }

    // ------------------------------------------------------------ écran de fin (EN-9894, EN-9896)

    @Test
    fun ecranDeFinOutingsAvecEvenements() {
        val events = listOf(
            event(id = 1, title = "Événement test onboarding 1", online = true),
            event(id = 2, title = "Événement test onboarding 2", online = false),
        )
        // `outings` passe avant `both_actions` quand les deux sont choisis (EN-9896)
        showEndScreen(involvements = listOf("both_actions", "outings"), events = events)

        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_experience_event_title))) }
        onView(withId(R.id.tv_description)).check(matches(withText(R.string.onboarding_experience_event_content)))
        onView(withId(R.id.button_start)).check(matches(withText(R.string.onboarding_experience_event_button)))
        onView(withId(R.id.button_skip)).check(matches(withText(R.string.onboarding_experience_event_skip)))
        onView(withId(R.id.button_start)).check(matches(isDisplayed()))
        onView(withId(R.id.button_skip)).check(matches(isDisplayed()))
        onView(withId(R.id.btn_back)).check(matches(not(isDisplayed())))

        // Illustration (avec croix de fermeture, sans badge) à la place de l'animation
        onView(withId(R.id.card_outings_illustration)).check(matches(isDisplayed()))
        onView(withId(R.id.btn_outings_close)).check(matches(isDisplayed()))
        onView(withId(R.id.lottie_animation)).check(matches(not(isDisplayed())))
        endShots.shoot("outings_avec_evenements_haut")

        // Mini-cards : titre, date et mention « En ligne » dans la description d'accessibilité
        onView(withId(R.id.compose_events)).perform(scrollTo())
        composeRule.onNode(hasContentDescription("Événement test onboarding 1", substring = true)).assertIsDisplayed()
        composeRule.onNode(hasContentDescription(string(R.string.online), substring = true)).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Événement test onboarding 2", substring = true)).assertIsDisplayed()
        endShots.shoot("outings_avec_evenements_cards")
    }

    @Test
    fun ecranDeFinOutingsSansEvenement() {
        showEndScreen(involvements = listOf("outings"), events = emptyList())

        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_no_event_title))) }
        onView(withId(R.id.tv_description)).check(matches(withText(R.string.onboarding_no_event_content)))
        onView(withId(R.id.button_start)).check(matches(withText(R.string.onboarding_no_event_button)))
        onView(withId(R.id.button_skip)).check(matches(withText(R.string.onboarding_congrats_skip)))
        // Aucune carte ni illustration d'événements
        onView(withId(R.id.compose_events)).check(matches(not(isDisplayed())))
        onView(withId(R.id.card_outings_illustration)).check(matches(not(isDisplayed())))
        endShots.shoot("outings_sans_evenement")
    }

    @Test
    fun ecranDeFinBothActionsSansOutings() {
        // Sans `outings`, `both_actions` reste l'écran de fin
        showEndScreen(involvements = listOf("both_actions"), events = emptyList())

        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_start_action_title))) }
        onView(withId(R.id.button_start)).check(matches(withText(R.string.onboarding_start_action_button)))
        onView(withId(R.id.compose_events)).check(matches(not(isDisplayed())))
        endShots.shoot("both_actions")
    }

    // ------------------------------------------------------------ outils

    /**
     * Lance l'onboarding avec le compte de test connecté, puis détache l'utilisateur du ViewModel :
     * rien de ce compte (profil, listes) n'influence le parcours, et rien ne lui est renvoyé.
     */
    private fun launchOnboarding(preference: String? = null, association: Boolean = false) {
        EnhancedOnboarding.preference = preference
        EnhancedOnboarding.isAssociationFromSummary = association
        val launched = ActivityScenario.launch(EnhancedOnboarding::class.java)
        scenario = launched
        // `onCreate` passe le flag association à true pour un compte association
        assumeFalse(
            "Compte de test association : parcours différent (hors périmètre de ce scénario)",
            !association && EnhancedOnboarding.isAssociationMode()
        )
        launched.onActivity { viewModel(it).user = null }
    }

    /**
     * Saute directement à l'écran de fin (sans passer par les étapes ni l'enregistrement) avec les
     * involvements donnés comme sélectionnés et des événements simulés.
     */
    private fun showEndScreen(involvements: List<String>, events: List<Events>) {
        OnboardingCongratsFragment.eventsPageFetcherOverride = { page, _, onResult ->
            onResult(if (page == 1) events else emptyList())
        }
        launchOnboarding()
        waitForView(R.id.button_start)
        requireNotNull(scenario).onActivity { activity ->
            val vm = viewModel(activity)
            vm.actionsWishes.value = involvements.map {
                InterestForAdapter(icon = 0, title = it, subtitle = "", isSelected = true, id = it)
            }
            // Mode non-association (garanti par launchOnboarding) : affiche le fragment de fin, sans `register`
            vm.setOnboardingFifthStep(true)
        }
    }

    private fun event(id: Int, title: String, online: Boolean) = Events(
        id = id,
        title = title,
        online = online,
        metadata = EventMetadata(startsAt = Date(System.currentTimeMillis() + 3 * 24 * 3600 * 1000L)),
    )

    private fun viewModel(activity: EnhancedOnboarding) = ViewModelProvider(activity)[OnboardingViewModel::class.java]

    private fun currentStep(): Int {
        var step = -1
        requireNotNull(scenario).onActivity { step = viewModel(it).step }
        return step
    }

    /** Clique sur le bouton « suivant » de l'étape (dans le scroll si besoin, sinon directement). */
    private fun clickNext(buttonId: Int) {
        try {
            onView(withId(buttonId)).perform(scrollTo(), click())
        } catch (e: PerformException) {
            onView(withId(buttonId)).perform(click())
        }
    }

    /** Les transitions de fragment passent par des LiveData postées : réessaie jusqu'à ce que l'écran soit là. */
    private fun eventually(timeoutMs: Long = 10_000, block: () -> Unit) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            try {
                block()
                return
            } catch (e: Throwable) {
                if (SystemClock.elapsedRealtime() > deadline) throw e
                SystemClock.sleep(100)
            }
        }
    }
}
