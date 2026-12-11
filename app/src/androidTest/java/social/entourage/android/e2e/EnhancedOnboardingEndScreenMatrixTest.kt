package social.entourage.android.e2e

import android.app.Activity
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.PerformException
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.android.material.bottomnavigation.BottomNavigationView
import okhttp3.Request
import okio.Timeout
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import social.entourage.android.EntourageApplication
import social.entourage.android.MainActivity
import social.entourage.android.R
import social.entourage.android.grantPermissionsRule
import social.entourage.android.actions.create.CreateActionActivity
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.api.ApiModule
import social.entourage.android.api.model.EventMetadata
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.User
import social.entourage.android.api.request.UserRequest
import social.entourage.android.api.request.UserResponse
import social.entourage.android.enhanced_onboarding.EnhancedOnboarding
import social.entourage.android.enhanced_onboarding.OnboardingViewModel
import social.entourage.android.enhanced_onboarding.fragments.EnhancedOnboardingAssoFragment
import social.entourage.android.enhanced_onboarding.fragments.OnboardingCongratsFragment
import social.entourage.android.main_filter.MainFilterActivity
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.Collections
import java.util.Date

/**
 * Matrice E2E de l'onboarding amélioré : 3 types d'utilisateur (offrir de l'aide, demander de l'aide,
 * association) x configurations de l'écran de fin (involvements x état des événements, EN-9894 / EN-9896).
 *
 * Chaque cas joue le VRAI parcours du type d'utilisateur (étapes différentes selon le type : l'association n'a ni
 * catégories ni disponibilités, la personne isolée saute les disponibilités), avec les écrans pré-remplis par
 * l'utilisateur EN MÉMOIRE (`OnboardingViewModel.user = User()` construit par le test : le compte de test n'est jamais
 * lu pour le profil), puis l'écran de fin. Un dossier de captures par cas (`E2EScreenshot(<type>__<config>)`).
 *
 * Aucune écriture sur le compte de test staging :
 *  - `userRequest.updateUser` (PATCH du profil déclenché par `register` / `registerAndQuit`) est remplacé par un double
 *    qui répond OK sans réseau (voir [installUserRequestFake]) ;
 *  - les événements sont simulés via `OnboardingCongratsFragment.eventsPageFetcherOverride` (pagination EVENTS_PER_PAGE = 20 par page) ;
 *  - on ne clique jamais « Terminer » de l'écran association (il met à jour le partenaire).
 * Le test saute (Assume) si le compte de test est un compte association (flag posé par l'activité à son lancement).
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class EnhancedOnboardingEndScreenMatrixTest : EntourageTestAfterLogin() {

    // La home affiche la demande de permission de notifications : sans elle MainActivity n'est jamais au premier plan
    @get:Rule(order = 0)
    val permissionRule: TestRule =
        grantPermissionsRule(android.Manifest.permission.POST_NOTIFICATIONS)

    @get:Rule(order = 1)
    val composeRule = createEmptyComposeRule()

    private enum class UserType(val tag: String) { OFFER("offer_help"), ASK("ask_help"), ASSO("association") }

    private enum class Expected { OUTINGS_WITH_EVENTS, NO_EVENT, BOTH_ACTIONS, RESOURCES, NEIGHBORHOODS, DEFAULT, ASK_HELP }

    private data class Config(
        val tag: String,
        val involvements: List<String>,
        val interests: List<String>,
        val matching: List<Events>,
        val zone: List<Events>,
        /** Titres attendus, dans l'ordre d'affichage, pour l'écran « outings avec événements ». */
        val expectedCards: List<String>? = null,
        /** Appels attendus (page, intérêts) au fetcher d'événements, dans l'ordre. */
        val expectedCalls: List<Pair<Int, String>>? = null,
        /** `savedGroupInterestsFromOnboarding` attendu une fois l'écran de fin chargé. */
        val interestsAfter: List<String>? = null,
    )

    private var scenario: ActivityScenario<EnhancedOnboarding>? = null
    private var savedPreference: String? = null
    private var savedAssociationFlag: Boolean? = null
    private var savedInterests: List<String> = emptyList()
    private var realUserRequest: UserRequest? = null
    private val patches = Collections.synchronizedList(mutableListOf<Map<*, *>>())
    private val fetchCalls = Collections.synchronizedList(mutableListOf<Pair<Int, String>>())
    private lateinit var shots: E2EScreenshot

    private fun string(@StringRes id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Before
    fun setUp() {
        super.setUp(InstrumentationRegistry.getInstrumentation().targetContext)
        savedPreference = EnhancedOnboarding.preference
        savedAssociationFlag = EnhancedOnboarding.isAssociationFromSummary
        savedInterests = MainFilterActivity.savedGroupInterestsFromOnboarding.toList()
        EnhancedOnboarding.isFromSettingsinterest = false
        EnhancedOnboarding.isFromSettingsDisponibility = false
        EnhancedOnboarding.isFromSettingsWishes = false
        EnhancedOnboarding.isFromSettingsActionCategorie = false
        MainActivity.isFromProfile = false
        installUserRequestFake()
    }

    @After
    override fun tearDown() {
        finishAllActivities()
        try { scenario?.close() } catch (_: Throwable) { }
        scenario = null
        OnboardingCongratsFragment.eventsPageFetcherOverride = null
        EnhancedOnboarding.preference = savedPreference
        EnhancedOnboarding.isAssociationFromSummary = savedAssociationFlag
        MainFilterActivity.savedGroupInterestsFromOnboarding.apply { clear(); addAll(savedInterests) }
        restoreUserRequest()
        super.tearDown()
    }

    // =================================================================== OFFRIR DE L'AIDE (riverain)

    @Test fun offerHelp_c01_outingsEventsMatchingInterests() = endScreenCase(UserType.OFFER, MATCHING, Expected.OUTINGS_WITH_EVENTS, walk = true)
    @Test fun offerHelp_c02_outingsMoreThan10Events() = endScreenCase(UserType.OFFER, OVER_10, Expected.OUTINGS_WITH_EVENTS)
    @Test fun offerHelp_c03_outingsFallback5Soonest() = endScreenCase(UserType.OFFER, FALLBACK_MANY, Expected.OUTINGS_WITH_EVENTS)
    @Test fun offerHelp_c04_outingsFallbackAtMost5() = endScreenCase(UserType.OFFER, FALLBACK_FEW, Expected.OUTINGS_WITH_EVENTS)
    @Test fun offerHelp_c05_outingsNoEventAtAll() = endScreenCase(UserType.OFFER, NO_EVENT, Expected.NO_EVENT)
    @Test fun offerHelp_c06_outingsAndBothActions() = endScreenCase(UserType.OFFER, OUTINGS_AND_BOTH, Expected.OUTINGS_WITH_EVENTS)
    @Test fun offerHelp_c07_bothActionsOnly() = endScreenCase(UserType.OFFER, BOTH_ONLY, Expected.BOTH_ACTIONS)
    @Test fun offerHelp_c08_resourcesOnly() = endScreenCase(UserType.OFFER, RESOURCES_ONLY, Expected.RESOURCES)
    @Test fun offerHelp_c09_neighborhoodsOnly() = endScreenCase(UserType.OFFER, NEIGHBORHOODS_ONLY, Expected.NEIGHBORHOODS)
    @Test fun offerHelp_c10_noInvolvement() = endScreenCase(UserType.OFFER, NO_INVOLVEMENT, Expected.DEFAULT)
    @Test fun offerHelp_c12_outingsBothActionsAndResources() = endScreenCase(UserType.OFFER, OUTINGS_BOTH_RESOURCES, Expected.OUTINGS_WITH_EVENTS)
    @Test fun offerHelp_c13_bothActionsAndResources() = endScreenCase(UserType.OFFER, BOTH_AND_RESOURCES, Expected.BOTH_ACTIONS)
    @Test fun offerHelp_c11_outingsNoInterestsAllPages() = endScreenCase(UserType.OFFER, NO_INTERESTS, Expected.OUTINGS_WITH_EVENTS)

    // =================================================================== DEMANDER DE L'AIDE (isolé / précaire)

    @Test fun askHelp_c01_outingsEventsMatchingInterests() = endScreenCase(UserType.ASK, MATCHING, Expected.OUTINGS_WITH_EVENTS, walk = true)
    @Test fun askHelp_c02_outingsMoreThan10Events() = endScreenCase(UserType.ASK, OVER_10, Expected.OUTINGS_WITH_EVENTS)
    @Test fun askHelp_c03_outingsFallback5Soonest() = endScreenCase(UserType.ASK, FALLBACK_MANY, Expected.OUTINGS_WITH_EVENTS)
    @Test fun askHelp_c04_outingsFallbackAtMost5() = endScreenCase(UserType.ASK, FALLBACK_FEW, Expected.OUTINGS_WITH_EVENTS)
    @Test fun askHelp_c05_outingsNoEventAtAll() = endScreenCase(UserType.ASK, NO_EVENT, Expected.NO_EVENT)
    @Test fun askHelp_c06_outingsAndBothActions() = endScreenCase(UserType.ASK, OUTINGS_AND_BOTH, Expected.OUTINGS_WITH_EVENTS)
    @Test fun askHelp_c07_bothActionsOnly() = endScreenCase(UserType.ASK, BOTH_ONLY, Expected.ASK_HELP)
    @Test fun askHelp_c08_resourcesOnly() = endScreenCase(UserType.ASK, RESOURCES_ONLY, Expected.RESOURCES)
    @Test fun askHelp_c09_neighborhoodsOnly() = endScreenCase(UserType.ASK, NEIGHBORHOODS_ONLY, Expected.NEIGHBORHOODS)
    @Test fun askHelp_c10_noInvolvement() = endScreenCase(UserType.ASK, NO_INVOLVEMENT, Expected.DEFAULT)
    @Test fun askHelp_c12_outingsBothActionsAndResources() = endScreenCase(UserType.ASK, OUTINGS_BOTH_RESOURCES, Expected.OUTINGS_WITH_EVENTS)
    @Test fun askHelp_c13_bothActionsAndResources() = endScreenCase(UserType.ASK, BOTH_AND_RESOURCES, Expected.ASK_HELP)
    @Test fun askHelp_c11_outingsNoInterestsAllPages() = endScreenCase(UserType.ASK, NO_INTERESTS, Expected.OUTINGS_WITH_EVENTS)

    /** Signal A du profil précaire : `preference == "contribution"` alors que l'objectif de l'utilisateur n'est pas « isolé » (les disponibilités ne sont pas sautées). */
    @Test fun askHelp_signalAPreferenceContribution_bothActions() =
        endScreenCase(UserType.ASK, BOTH_ONLY, Expected.ASK_HELP, signalAOnly = true, walk = true)

    @Test fun askHelp_signalAPreferenceContribution_outingsWithEvents() =
        endScreenCase(UserType.ASK, MATCHING, Expected.OUTINGS_WITH_EVENTS, signalAOnly = true, walk = true)

    // =================================================================== ASSOCIATION

    /** L'association n'a jamais l'écran de fin « classique » : involvements = orientations, étapes sans catégories ni disponibilités, écran final = description de l'association. */
    @Test fun association_flowOrientationsAll() = assoCase("flow_orientations_all", listOf("share", "guide", "help"), eventsAvailable = false)
    @Test fun association_flowOrientationShareOnly() = assoCase("flow_orientation_share_only", listOf("share"), eventsAvailable = false)
    @Test fun association_flowNoOrientation() = assoCase("flow_no_orientation", emptyList(), eventsAvailable = false)
    @Test fun association_eventsAvailableAreNotShown() = assoCase("events_available_not_shown", listOf("share", "guide"), eventsAvailable = true)

    @Test
    fun association_skipLeadsToHome() {
        assoCase("skip_to_home", listOf("share"), eventsAvailable = false)
        onView(withId(R.id.button_skip)).perform(scrollToIfPossible(), click())
        shots.shoot("apres_plus_tard")
        waitForMainTab(R.id.navigation_home)
        shots.shoot("accueil")
    }

    // =================================================================== CLICS DE L'ÉCRAN DE FIN (outings avec événements)

    @Test fun offerHelp_k1_outingsCrossGoesHome() = clickCase(UserType.OFFER, MATCHING, "cross", R.id.navigation_home)
    @Test fun offerHelp_k2_outingsSecondaryLinkGoesHome() = clickCase(UserType.OFFER, MATCHING, "skip", R.id.navigation_home)
    @Test fun offerHelp_k3_outingsPrimaryGoesToUnfilteredEvents() = clickCase(UserType.OFFER, MATCHING, "primary", R.id.navigation_events)
    @Test fun askHelp_k1_outingsCrossGoesHome() = clickCase(UserType.ASK, MATCHING, "cross", R.id.navigation_home)
    @Test fun askHelp_k2_outingsSecondaryLinkGoesHome() = clickCase(UserType.ASK, MATCHING, "skip", R.id.navigation_home)
    @Test fun askHelp_k3_outingsPrimaryGoesToUnfilteredEvents() = clickCase(UserType.ASK, MATCHING, "primary", R.id.navigation_events)
    @Test fun askHelp_k4_askHelpPrimaryOpensCreateDemand() = clickCase(UserType.ASK, BOTH_ONLY, "primary", null)
    @Test fun askHelp_k5_askHelpSecondaryGoesHome() = clickCase(UserType.ASK, BOTH_ONLY, "skip", R.id.navigation_home)
    @Test fun offerHelp_k4_bothActionsPrimaryOpensCreateContribution() = clickCase(UserType.OFFER, BOTH_ONLY, "primary", null)

    // =================================================================== Cas

    /**
     * [walk] : parcourt toutes les étapes jusqu'à l'écran de fin. Réservé à un cas par profil (et aux cas du
     * signal A, dont l'enchaînement des étapes diffère) : les autres cas sautent directement à l'écran de fin,
     * le parcours étant aussi couvert par EnhancedOnboardingScenarioTest.
     */
    private fun endScreenCase(type: UserType, config: Config, expected: Expected, signalAOnly: Boolean = false, walk: Boolean = false) {
        val name = if (signalAOnly) "${type.tag}__signalA_${config.tag}" else "${type.tag}__${config.tag}"
        shots = E2EScreenshot(name)
        prepare(config)
        launch(type, signalAOnly, config)
        if (walk) walkJourney(type, signalAOnly) else jumpToEnd(config.involvements)
        waitForEndScreen()
        assertEndScreen(expected, config)
    }

    private fun clickCase(type: UserType, config: Config, button: String, expectedTab: Int?) {
        val expected = if (config === BOTH_ONLY) {
            if (type == UserType.ASK) Expected.ASK_HELP else Expected.BOTH_ACTIONS
        } else Expected.OUTINGS_WITH_EVENTS
        shots = E2EScreenshot("${type.tag}__click_${button}_${config.tag}")
        prepare(config)
        launch(type, false, config)
        jumpToEnd(config.involvements)
        waitForEndScreen()
        assertEndScreen(expected, config)
        val id = when (button) {
            "cross" -> R.id.btn_outings_close
            "skip" -> R.id.button_skip
            else -> R.id.button_start
        }
        onView(withId(id)).perform(scrollToIfPossible(), click())
        if (expectedTab != null) {
            waitForMainTab(expectedTab)
            shots.shoot("destination")
            if (expectedTab == R.id.navigation_events) {
                // « Voir tous les événements » : liste complète, sans le filtre des intérêts d'onboarding
                eventually {
                    assertTrue("filtre d'intérêts encore appliqué", MainFilterActivity.savedGroupInterests.isEmpty())
                    assertFalse("filtre d'intérêts encore appliqué", MainFilterActivity.hasFilter)
                }
            }
        } else {
            val created = waitForActivity(CreateActionActivity::class.java)
            shots.shoot("destination_creation_action")
            assertTrue(created.intent.getBooleanExtra(social.entourage.android.tools.utils.Const.IS_ACTION_DEMAND, false) == (type == UserType.ASK))
        }
        assertTrue("PATCH du profil (intercepté) attendu", patches.isNotEmpty())
    }

    private fun assoCase(tag: String, orientations: List<String>, eventsAvailable: Boolean) {
        shots = E2EScreenshot("${UserType.ASSO.tag}__$tag")
        val events = if (eventsAvailable) (1..12).map { event(it, "Evt asso $it", it) } else emptyList()
        val config = Config(tag, orientations, listOf("sport"), events, events)
        prepare(config)
        launch(UserType.ASSO, false, config)
        walkJourney(UserType.ASSO, false)
        // Écran final de l'association : la description, jamais l'écran de fin classique ni les cartes d'événements
        eventually { onView(withId(R.id.button_finish)).check(matches(isDisplayed())) }
        onView(withId(R.id.button_skip)).check(matches(isDisplayed()))
        eventually {
            assertTrue(
                "écran final association attendu",
                currentFragment() is EnhancedOnboardingAssoFragment
            )
        }
        onView(withId(R.id.compose_events)).check(doesNotExist())
        assertTrue("aucune requête d'événements pour l'association", fetchCalls.isEmpty())
        assertEquals("register() de l'étape intérêts -> un PATCH", 1, patches.size)
        val body = (patches[0]["user"] as Map<*, *>)
        assertTrue("l'association envoie ses orientations", body.containsKey("orientations"))
        assertFalse("l'association n'envoie pas d'involvements", body.containsKey("involvements"))
        shots.shoot("fin_association_description")
    }

    // =================================================================== Préparation / parcours

    private fun prepare(config: Config) {
        fetchCalls.clear()
        patches.clear()
        MainFilterActivity.savedGroupInterestsFromOnboarding.apply { clear(); addAll(config.interests) }
        OnboardingCongratsFragment.eventsPageFetcherOverride = { page, interests, onResult ->
            fetchCalls.add(page to interests)
            val source = if (interests.isNotBlank()) config.matching else config.zone
            onResult(source.chunked(PER_PAGE).getOrElse(page - 1) { emptyList() })
        }
    }

    private fun launch(type: UserType, signalAOnly: Boolean, config: Config) {
        EnhancedOnboarding.preference = if (type == UserType.ASK && signalAOnly) "contribution" else null
        EnhancedOnboarding.isAssociationFromSummary = type == UserType.ASSO
        val launched = ActivityScenario.launch(EnhancedOnboarding::class.java)
        scenario = launched
        assumeFalse(
            "Compte de test association : le flag association est posé par l'activité, parcours différent",
            type != UserType.ASSO && EnhancedOnboarding.isAssociationMode()
        )
        launched.onActivity { activity ->
            val user = User().apply {
                goal = when (type) {
                    UserType.OFFER -> User.USER_GOAL_NEIGHBOUR
                    UserType.ASK -> if (signalAOnly) User.USER_GOAL_NEIGHBOUR else User.USER_GOAL_ALONE
                    UserType.ASSO -> User.USER_GOAL_ASSO
                }
                if (type == UserType.ASSO) orientations = ArrayList(config.involvements) else involvements = ArrayList(config.involvements)
                interests = ArrayList(config.interests)
            }
            viewModel(activity).user = user
        }
    }

    /** Étapes propres au type d'utilisateur, avec une capture à chacune. */
    private fun walkJourney(type: UserType, signalAOnly: Boolean) {
        waitForView(R.id.button_start)
        assertEquals(1, currentStep())
        shots.shoot("presentation")
        val asking = type == UserType.ASK
        if (type == UserType.ASSO) {
            // Association : involvements (orientations) -> intérêts -> écran final
            clickNext(R.id.button_start)
            eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.enhanced_onboarding_asso_wishes_title))) }
            assertEquals(2, currentStep())
            shots.shoot("orientations")
            clickNext(R.id.button_start)
            eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_interest_title))) }
            assertEquals(3, currentStep())
            shots.shoot("interets")
            clickNext(R.id.button_start) // register() -> écran final association
            return
        }
        clickNext(R.id.button_start)
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_interest_title))) }
        assertEquals(3, currentStep())
        shots.shoot("interets")
        clickNext(R.id.button_start)
        val categoriesTitle = if (asking) R.string.onboarding_category_title_alone else R.string.onboarding_category_title_neighbour
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(categoriesTitle))) }
        assertEquals(4, currentStep())
        shots.shoot("categories")
        clickNext(R.id.button_start)
        eventually { onView(withId(R.id.tv_title)).check(matches(withText(R.string.onboarding_action_wish_title))) }
        assertEquals(2, currentStep())
        shots.shoot("involvements")
        clickNext(R.id.button_start)
        val skipsAvailability = asking && !signalAOnly // personne isolée (objectif) : disponibilités sautées
        if (!skipsAvailability) {
            eventually {
                onView(withId(R.id.tv_title)).check(matches(withText(R.string.enhanced_onboarding_time_disponibility_title)))
            }
            assertEquals(5, currentStep())
            shots.shoot("disponibilites")
            clickNext(R.id.button_next)
        }
    }

    /** Saute au dernier écran sans le parcours (couvert par les cas `walk` et EnhancedOnboardingScenarioTest). */
    private fun jumpToEnd(involvements: List<String>) {
        waitForView(R.id.button_start)
        requireNotNull(scenario).onActivity { activity ->
            val vm = viewModel(activity)
            // Les involvements sont normalement posés par l'étape « involvements » : on les pose ici directement
            vm.actionsWishes.value = involvements.map {
                social.entourage.android.enhanced_onboarding.InterestForAdapter(icon = 0, title = it, subtitle = "", isSelected = true, id = it)
            }
            vm.setOnboardingFifthStep(true)
        }
    }

    private fun waitForEndScreen() {
        eventually(15_000) {
            onView(withId(R.id.button_skip)).check(matches(isDisplayed()))
            onView(withId(R.id.progressbar)).check(matches(not(isDisplayed())))
        }
    }

    // =================================================================== Assertions de l'écran de fin

    private fun assertEndScreen(expected: Expected, config: Config) {
        when (expected) {
            Expected.OUTINGS_WITH_EVENTS -> assertOutingsWithEvents(config)
            Expected.NO_EVENT -> {
                assertTexts(R.string.onboarding_no_event_title, R.string.onboarding_no_event_content, R.string.onboarding_no_event_button, R.string.onboarding_congrats_skip)
                assertNoEventCards()
            }
            Expected.BOTH_ACTIONS -> {
                assertTexts(R.string.onboarding_start_action_title, R.string.onboarding_start_action_content, R.string.onboarding_start_action_button, R.string.onboarding_congrats_skip)
                assertNoEventCards()
            }
            Expected.RESOURCES -> {
                assertTexts(R.string.onboarding_experience_resource_title, R.string.onboarding_experience_resource_content, R.string.onboarding_experience_resource_button, R.string.onboarding_congrats_skip)
                assertNoEventCards()
            }
            Expected.NEIGHBORHOODS -> {
                assertTexts(R.string.onboarding_ready_action_title, R.string.onboarding_ready_action_content, R.string.onboarding_ready_action_button, R.string.onboarding_congrats_skip)
                assertNoEventCards()
            }
            Expected.DEFAULT -> {
                assertTexts(R.string.onboarding_congrats_title, R.string.onboarding_congrats_content, R.string.onboarding_congrats_leave, R.string.onboarding_congrats_skip)
                assertNoEventCards()
            }
            Expected.ASK_HELP -> {
                assertTexts(R.string.onboarding_start_action_ask_title, R.string.onboarding_start_action_ask_content, R.string.onboarding_start_action_ask_button, R.string.onboarding_start_action_ask_skip)
                assertNoEventCards()
            }
        }
        if (expected != Expected.OUTINGS_WITH_EVENTS) {
            // Le Lottie des autres écrans est conservé (profils inchangés). Sa largeur est posée après l'affichage
            // de l'écran : sans capture d'écran avant, la vérification peut tomber pendant la mise en page.
            eventually { onView(withId(R.id.lottie_animation)).check(matches(isDisplayed())) }
        }
        config.expectedCalls?.let { assertEquals("appels au fetcher d'événements", it, fetchCalls.toList()) }
        config.interestsAfter?.let { assertEquals("intérêts d'onboarding mémorisés", it, MainFilterActivity.savedGroupInterestsFromOnboarding.toList()) }
        if (expected != Expected.OUTINGS_WITH_EVENTS) shots.shoot("fin_haut")
    }

    private fun assertTexts(@StringRes title: Int, @StringRes content: Int, @StringRes button: Int, @StringRes skip: Int) {
        onView(withId(R.id.tv_title)).check(matches(withText(title)))
        onView(withId(R.id.tv_description)).check(matches(withText(content)))
        onView(withId(R.id.button_start)).check(matches(withText(button)))
        onView(withId(R.id.button_skip)).check(matches(withText(skip)))
        onView(withId(R.id.btn_back)).check(matches(not(isDisplayed())))
    }

    private fun assertNoEventCards() {
        onView(withId(R.id.compose_events)).check(matches(not(isDisplayed())))
        onView(withId(R.id.card_outings_illustration)).check(matches(not(isDisplayed())))
        onView(withId(R.id.btn_outings_close)).check(matches(not(isDisplayed())))
    }

    private fun assertOutingsWithEvents(config: Config) {
        assertTexts(R.string.onboarding_experience_event_title, R.string.onboarding_experience_event_content, R.string.onboarding_experience_event_button, R.string.onboarding_experience_event_skip)
        // Textes exacts de la maquette
        onView(withId(R.id.tv_title)).check(matches(withText("Des activités conviviales vous attendent !")))
        onView(withId(R.id.tv_description)).check(matches(withText("Des moments simples, en présentiel ou en ligne. Pour vivre des rencontres d'égal à égal.")))
        onView(withId(R.id.button_skip)).check(matches(withText("Aller à la page d'accueil")))
        // Photo sans l'ancien badge, croix en haut à droite de la photo, pas de Lottie
        onView(withId(R.id.card_outings_illustration)).check(matches(isDisplayed()))
        onView(withText(containsString("Entre membres"))).check(doesNotExist())
        onView(withId(R.id.btn_outings_close)).check(matches(isDisplayed()))
        onView(withId(R.id.lottie_animation)).check(matches(not(isDisplayed())))
        requireNotNull(scenario).onActivity { activity ->
            val card = activity.findViewById<View>(R.id.card_outings_illustration)
            val cross = activity.findViewById<View>(R.id.btn_outings_close)
            val c = IntArray(2).also { card.getLocationOnScreen(it) }
            val x = IntArray(2).also { cross.getLocationOnScreen(it) }
            assertTrue("croix dans la moitié droite de la photo", x[0] + cross.width / 2 > c[0] + card.width / 2)
            assertTrue("croix dans la moitié haute de la photo", x[1] + cross.height / 2 < c[1] + card.height / 2)
            val description = activity.findViewById<android.widget.TextView>(R.id.tv_description)
            assertEquals("sous-titre gris", 0xFF707070.toInt(), description.currentTextColor)
            val fifteenSp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 15f, activity.resources.displayMetrics)
            assertEquals("sous-titre 15sp", fifteenSp, description.textSize, 0.5f)
        }
        shots.shoot("fin_haut")
        // Mini-cards : nombre, ordre, règles de repli
        config.expectedCards?.let { expected ->
            eventually(15_000) { assertEquals("cartes affichées (appels fetcher : ${fetchCalls.toList()})", expected, cardTitles()) }
        } ?: eventually { assertTrue("au moins une carte", cardTitles().isNotEmpty()) }
        // Bas de la liste : la dernière carte (la 5e du repli, la dernière page sinon) doit être entièrement visible
        requireNotNull(scenario).onActivity { activity ->
            var v: android.view.ViewParent? = activity.findViewById<View>(R.id.compose_events).parent
            while (v != null && v !is androidx.core.widget.NestedScrollView) v = v.parent
            (v as? androidx.core.widget.NestedScrollView)?.fullScroll(View.FOCUS_DOWN)
        }
        shots.shoot("fin_cartes_bas_de_liste")
    }

    /** Titres des mini-cards, dans l'ordre vertical d'affichage (le contenu d'accessibilité est « titre. date · En ligne »). */
    private fun cardTitles(): List<String> {
        composeRule.waitForIdle()
        return composeRule.onAllNodes(hasContentDescription("Evt", substring = true))
            .fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }
            .map { it.config.getOrNull(SemanticsProperties.ContentDescription)!!.first().substringBefore(". ") }
    }

    // =================================================================== Navigation après sortie

    private fun waitForMainTab(tabId: Int) {
        eventually(20_000) {
            val main = resumed(MainActivity::class.java) ?: error("MainActivity pas au premier plan")
            val selected = main.findViewById<BottomNavigationView>(R.id.nav_view).selectedItemId
            assertEquals("onglet sélectionné", tabId, selected)
        }
    }

    private fun waitForActivity(clazz: Class<out Activity>): Activity {
        var found: Activity? = null
        eventually(20_000) { found = resumed(clazz) ?: error("${clazz.simpleName} pas au premier plan") }
        return found!!
    }

    private fun <T : Activity> resumed(clazz: Class<T>): T? {
        var result: T? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            result = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance(clazz).firstOrNull()
        }
        return result
    }

    private fun finishAllActivities() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            listOf(Stage.RESUMED, Stage.STARTED, Stage.PAUSED, Stage.STOPPED, Stage.CREATED).forEach { stage ->
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage).forEach { it.finish() }
            }
        }
    }

    // =================================================================== Double du PATCH profil

    private class FakeCall(private val result: Response<UserResponse>) : Call<UserResponse> {
        private var executed = false
        private var cancelled = false
        override fun execute(): Response<UserResponse> { executed = true; return result }
        override fun enqueue(callback: Callback<UserResponse>) { executed = true; callback.onResponse(this, result) }
        override fun isExecuted() = executed
        override fun cancel() { cancelled = true }
        override fun isCanceled() = cancelled
        override fun clone(): Call<UserResponse> = FakeCall(result)
        override fun request(): Request = Request.Builder().url("http://localhost/").build()
        override fun timeout(): Timeout = Timeout.NONE
    }

    private fun installUserRequestFake() {
        val api = EntourageApplication.get().apiModule
        val field = ApiModule::class.java.getDeclaredField("userRequest").apply { isAccessible = true }
        val real = field.get(api) as UserRequest
        realUserRequest = real
        val fake = Proxy.newProxyInstance(UserRequest::class.java.classLoader, arrayOf(UserRequest::class.java)) { _, method, args ->
            if (method.name == "updateUser") {
                patches.add(args!![0] as Map<*, *>)
                FakeCall(Response.success<UserResponse>(null))
            } else {
                try { method.invoke(real, *(args ?: emptyArray())) } catch (e: InvocationTargetException) { throw e.targetException }
            }
        } as UserRequest
        field.set(api, fake)
    }

    private fun restoreUserRequest() {
        val real = realUserRequest ?: return
        val api = EntourageApplication.get().apiModule
        ApiModule::class.java.getDeclaredField("userRequest").apply { isAccessible = true }.set(api, real)
        realUserRequest = null
    }

    // =================================================================== Outils

    private fun event(id: Int, title: String, inDays: Int?, online: Boolean = false) = Events(
        id = id,
        title = title,
        online = online,
        metadata = EventMetadata(startsAt = inDays?.let { Date(System.currentTimeMillis() + it * 24 * 3600 * 1000L) }),
    )

    private fun viewModel(activity: EnhancedOnboarding) = ViewModelProvider(activity)[OnboardingViewModel::class.java]

    private fun currentStep(): Int {
        var step = -1
        requireNotNull(scenario).onActivity { step = viewModel(it).step }
        return step
    }

    private fun currentFragment(): androidx.fragment.app.Fragment? {
        var f: androidx.fragment.app.Fragment? = null
        requireNotNull(scenario).onActivity { f = it.supportFragmentManager.fragments.lastOrNull() }
        return f
    }

    private fun scrollToIfPossible() = object : androidx.test.espresso.ViewAction {
        override fun getConstraints() = androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom(View::class.java)
        override fun getDescription() = "scrollTo si dans un scroll, sinon rien"
        override fun perform(uiController: androidx.test.espresso.UiController, view: View) {
            try { scrollTo().perform(uiController, view) } catch (_: PerformException) { /* hors scroll */ }
        }
    }

    private fun clickNext(buttonId: Int) {
        try {
            onView(withId(buttonId)).perform(scrollTo(), click())
        } catch (e: PerformException) {
            onView(withId(buttonId)).perform(click())
        }
    }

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

    // =================================================================== Jeux de données

    private companion object {
        /** Taille de page réelle de l'écran de fin (`events.list.EVENTS_PER_PAGE`, 20) */
        val PER_PAGE = social.entourage.android.events.list.EVENTS_PER_PAGE
        private val INTERESTS = listOf("sport")

        fun ev(id: Int, title: String, inDays: Int?, online: Boolean = false) = Events(
            id = id,
            title = title,
            online = online,
            metadata = EventMetadata(startsAt = inDays?.let { Date(System.currentTimeMillis() + it * 24 * 3600 * 1000L) }),
        )

        val MATCHING = Config(
            "c01_outings_events_matching_interests",
            involvements = listOf("outings"), interests = INTERESTS,
            matching = listOf(ev(1, "Evt sport 1", 3, online = true), ev(2, "Evt sport 2", 5), ev(3, "Evt sport 3", 8)),
            zone = listOf(ev(90, "Evt zone 90", 1)),
            expectedCards = listOf("Evt sport 1", "Evt sport 2", "Evt sport 3"),
            expectedCalls = listOf(1 to "sport"),
            interestsAfter = INTERESTS,
        )

        val OVER_10 = Config(
            "c02_outings_more_than_10_events_no_limit",
            involvements = listOf("outings"), interests = INTERESTS,
            matching = (1..45).map { ev(it, "Evt sport %02d".format(it), it) },
            zone = listOf(ev(90, "Evt zone 90", 1)),
            expectedCards = (1..45).map { "Evt sport %02d".format(it) },
            expectedCalls = listOf(1 to "sport", 2 to "sport", 3 to "sport"),
            interestsAfter = INTERESTS,
        )

        // 12 événements de la zone, désordonnés (J+9, J+3, J+14, J+1, J+20, J+6, J+11, J+2, J+30, J+4, J+8, sans date) : les 5 plus proches, dans l'ordre
        val FALLBACK_MANY = Config(
            "c03_outings_fallback_5_soonest_sorted",
            involvements = listOf("outings"), interests = INTERESTS,
            matching = emptyList(),
            zone = listOf(
                ev(1, "Evt J+09", 9), ev(2, "Evt J+03", 3), ev(3, "Evt J+14", 14), ev(4, "Evt J+01", 1),
                ev(5, "Evt J+20", 20), ev(6, "Evt J+06", 6), ev(7, "Evt J+11", 11), ev(8, "Evt J+02", 2),
                ev(9, "Evt J+30", 30), ev(10, "Evt J+04", 4), ev(11, "Evt J+08", 8), ev(12, "Evt sans date", null),
            ),
            expectedCards = listOf("Evt J+01", "Evt J+02", "Evt J+03", "Evt J+04", "Evt J+06"),
            expectedCalls = listOf(1 to "sport", 1 to ""),
            interestsAfter = emptyList(),
        )

        val FALLBACK_FEW = Config(
            "c04_outings_fallback_at_most_5",
            involvements = listOf("outings"), interests = INTERESTS,
            matching = emptyList(),
            zone = listOf(ev(1, "Evt J+07", 7), ev(2, "Evt J+02", 2, online = true), ev(3, "Evt J+05", 5), ev(4, "Evt sans date", null)),
            expectedCards = listOf("Evt J+02", "Evt J+05", "Evt J+07", "Evt sans date"),
            expectedCalls = listOf(1 to "sport", 1 to ""),
            interestsAfter = emptyList(),
        )

        val NO_EVENT = Config(
            "c05_outings_no_event_at_all",
            involvements = listOf("outings"), interests = INTERESTS,
            matching = emptyList(), zone = emptyList(),
            expectedCalls = listOf(1 to "sport", 1 to ""),
            interestsAfter = emptyList(),
        )

        val OUTINGS_AND_BOTH = Config(
            "c06_outings_and_both_actions",
            involvements = listOf("both_actions", "outings"), interests = INTERESTS,
            matching = listOf(ev(1, "Evt sport 1", 3), ev(2, "Evt sport 2", 4)),
            zone = emptyList(),
            expectedCards = listOf("Evt sport 1", "Evt sport 2"),
            expectedCalls = listOf(1 to "sport"),
        )

        val OUTINGS_BOTH_RESOURCES = Config(
            "c12_outings_both_actions_and_resources",
            involvements = listOf("resources", "both_actions", "outings"), interests = INTERESTS,
            matching = listOf(ev(1, "Evt sport 1", 3), ev(2, "Evt sport 2", 4)),
            zone = emptyList(),
            expectedCards = listOf("Evt sport 1", "Evt sport 2"),
            expectedCalls = listOf(1 to "sport"),
        )

        val BOTH_AND_RESOURCES = Config(
            "c13_both_actions_and_resources",
            involvements = listOf("resources", "both_actions"), interests = INTERESTS,
            matching = listOf(ev(1, "Evt sport 1", 3)), zone = listOf(ev(2, "Evt zone 2", 2)),
        )

        val BOTH_ONLY = Config(
            "c07_both_actions_only",
            involvements = listOf("both_actions"), interests = INTERESTS,
            matching = listOf(ev(1, "Evt sport 1", 3)), zone = listOf(ev(2, "Evt zone 2", 2)),
        )

        val RESOURCES_ONLY = Config(
            "c08_resources_only",
            involvements = listOf("resources"), interests = INTERESTS,
            matching = listOf(ev(1, "Evt sport 1", 3)), zone = listOf(ev(2, "Evt zone 2", 2)),
        )

        val NEIGHBORHOODS_ONLY = Config(
            "c09_neighborhoods_only",
            involvements = listOf("neighborhoods"), interests = INTERESTS,
            matching = listOf(ev(1, "Evt sport 1", 3)), zone = listOf(ev(2, "Evt zone 2", 2)),
        )

        val NO_INVOLVEMENT = Config(
            "c10_no_involvement",
            involvements = emptyList(), interests = INTERESTS,
            matching = listOf(ev(1, "Evt sport 1", 3)), zone = listOf(ev(2, "Evt zone 2", 2)),
        )

        // Aucun intérêt choisi : pas de repli, toutes les pages de la zone sont chargées (20 + 5)
        val NO_INTERESTS = Config(
            "c11_outings_no_interests_all_pages",
            involvements = listOf("outings"), interests = emptyList(),
            matching = emptyList(),
            zone = (1..25).map { ev(it, "Evt zone %02d".format(it), it) },
            expectedCards = (1..25).map { "Evt zone %02d".format(it) },
            expectedCalls = listOf(1 to "", 2 to ""),
            interestsAfter = emptyList(),
        )
    }
}
