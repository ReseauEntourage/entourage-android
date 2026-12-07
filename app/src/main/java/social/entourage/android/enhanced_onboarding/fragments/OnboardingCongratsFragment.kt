package social.entourage.android.enhanced_onboarding.fragments

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import social.entourage.android.EntourageApplication
import social.entourage.android.MainActivity
import social.entourage.android.R
import social.entourage.android.api.model.EventActionLocationFilters
import social.entourage.android.api.model.Events
import social.entourage.android.databinding.FragmentOnboardingCongratsFragmentBinding
import social.entourage.android.enhanced_onboarding.EnhancedOnboarding
import social.entourage.android.api.request.EventsListWrapper
import social.entourage.android.enhanced_onboarding.OnboardingEndScreen
import social.entourage.android.enhanced_onboarding.OnboardingEventUi
import social.entourage.android.enhanced_onboarding.OnboardingEventsList
import social.entourage.android.enhanced_onboarding.OnboardingEventsLoader
import social.entourage.android.enhanced_onboarding.OnboardingViewModel
import social.entourage.android.enhanced_onboarding.resolveOnboardingEndScreen
import social.entourage.android.enhanced_onboarding.toOnboardingEventUi
import social.entourage.android.events.details.feed.EventFeedActivity
import social.entourage.android.events.list.EVENTS_PER_PAGE
import social.entourage.android.language.LanguageManager
import social.entourage.android.main_filter.MainFilterActivity
import social.entourage.android.tools.log.AnalyticsEvents
import social.entourage.android.tools.utils.Const
import timber.log.Timber
import java.text.DateFormat

class OnboardingCongratsFragment: Fragment() {

    private lateinit var binding: FragmentOnboardingCongratsFragmentBinding
    private lateinit var viewModel: OnboardingViewModel
    private var eventsLoader: OnboardingEventsLoader? = null
    private val eventCards = mutableStateListOf<OnboardingEventUi>()
    private var currentFilters = EventActionLocationFilters()
    var haveEvent = false
    var category: String? = "both_actions"
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        binding = FragmentOnboardingCongratsFragmentBinding.inflate(inflater, container, false)
        viewModel = ViewModelProvider(requireActivity()).get(OnboardingViewModel::class.java)

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        AnalyticsEvents.logEvent(AnalyticsEvents.onboarding_end_view)
        // L'écran de fin masque la flèche retour : le conteneur remonte alors à y = 0, sous la barre d'état.
        // On réserve donc l'inset du haut (barre d'état + encoche) pour que le contenu qui défile ne la touche pas.
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val top = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            binding.viewParent.updatePadding(top = top)
            windowInsets
        }
        ViewCompat.requestApplyInsets(binding.root)
        binding.lottieAnimation.setAnimation(R.raw.congrats_animation)
        binding.lottieAnimation.playAnimation()
        binding.buttonStart.setOnClickListener { onPrimaryButtonClick() }
        binding.buttonSkip.setOnClickListener { onSkipClick() }
        // Croix de l'illustration : même action que le lien secondaire
        binding.btnOutingsClose.setOnClickListener { onSkipClick() }
        binding.composeEvents.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        binding.composeEvents.setContent {
            OnboardingEventsList(eventCards, onClick = { onEventClick(it) })
        }

        eventCards.clear()
        val loader = OnboardingEventsLoader(EVENTS_PER_PAGE, ::fetchEventsPage)
        eventsLoader = loader
        val dateFormat = DateFormat.getDateTimeInstance(
            DateFormat.MEDIUM, DateFormat.SHORT, LanguageManager.getLocaleFromPreferences(requireContext())
        )
        loader.load(
            interests = MainFilterActivity.savedGroupInterestsFromOnboarding.joinToString(","),
            onFirstPage = { events, filteredByInterests ->
                // Repli sans filtre : l'onglet Événements ne doit pas s'ouvrir pré-filtré sur des intérêts sans résultat.
                if (!filteredByInterests) MainFilterActivity.savedGroupInterestsFromOnboarding.clear()
                haveEvent = events.isNotEmpty()
                eventCards.addAll(events.map { it.toOnboardingEventUi(dateFormat) })
                showEndScreen()
            },
            onNextPage = { events -> eventCards.addAll(events.map { it.toOnboardingEventUi(dateFormat) }) },
        )
    }

    override fun onDestroyView() {
        eventsLoader?.cancel()
        eventsLoader = null
        super.onDestroyView()
    }

    /**
     * Un tap sur une card ouvre la fiche de l'événement par-dessus l'écran de fin, qui reste en place :
     * l'onboarding ne se ferme que par le bouton principal, le lien secondaire ou la croix. Sans id exploitable : comme le bouton principal.
     */
    private fun onEventClick(event: OnboardingEventUi) {
        val eventId = event.id ?: return onPrimaryButtonClick()
        AnalyticsEvents.logEvent(AnalyticsEvents.onboarding_end_congrats_clic_on_ + category)
        startActivity(Intent(requireContext(), EventFeedActivity::class.java).putExtra(Const.EVENT_ID, eventId))
    }

    /** Lien secondaire et croix : ferment l'onboarding vers la home, sans catégorie, pas comme le bouton principal. */
    private fun onSkipClick() {
        AnalyticsEvents.logEvent(AnalyticsEvents.onboarding_end_skip_clic)
        viewModel.registerAndQuit(null)
    }

    private fun onPrimaryButtonClick() {
        AnalyticsEvents.logEvent(AnalyticsEvents.onboarding_end_browse_events_clic)
        AnalyticsEvents.logEvent(AnalyticsEvents.onboarding_end_congrats_clic_on_ + category)
        viewModel.registerAndQuit(category)
    }

    private fun fetchEventsPage(page: Int, interests: String, onResult: (List<Events>?) -> Unit) {
        eventsPageFetcherOverride?.let { override ->
            override(page, interests, onResult)
            return
        }
        EntourageApplication.get().apiModule.eventsRequest.getAllEventsWithFilter(
            page,
            EVENTS_PER_PAGE,
            interests,
            currentFilters.travel_distance(),
            currentFilters.latitude(),
            currentFilters.longitude(),
            "future",
        ).enqueue(object : Callback<EventsListWrapper> {
            override fun onResponse(call: Call<EventsListWrapper>, response: Response<EventsListWrapper>) {
                onResult(if (response.isSuccessful) response.body()?.allEvents else null)
            }

            override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                Timber.tag("OnboardingCongrats").e("Failed to fetch events: ${t.message}")
                onResult(null)
            }
        })
    }

    override fun onResume() {
        super.onResume()
        viewModel.toggleBtnBack(false)

    }

    private fun showEndScreen() {
        configureOnboardingView()
        if(MainActivity.isFromProfile) {
            binding.buttonStart.text = "Revenir au profil"
        }
        binding.progressbar.visibility = View.GONE
        binding.viewParent.visibility = View.VISIBLE
    }

    /** Illustration (avec sa croix) et mini-cards à la place de l'animation (EN-9894). */
    private fun showOutingsWithEventsContent() {
        binding.lottieAnimation.cancelAnimation()
        binding.lottieAnimation.visibility = View.GONE
        binding.cardOutingsIllustration.visibility = View.VISIBLE
        binding.composeEvents.visibility = View.VISIBLE
        // Maquette : description en gris 15 sp (le layout, commun à tous les profils, la veut noire en 18 sp).
        binding.tvDescription.setTextColor(0xFF707070.toInt())
        binding.tvDescription.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        binding.tvTitle.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = (20 * resources.displayMetrics.density).toInt()
        }
    }

    private fun configureOnboardingView() {
        val categoriesList = viewModel.actionsWishes.value?.filter { it.isSelected }?.map { it.id } ?: listOf()
        var titleRes = R.string.onboarding_congrats_title
        var contentRes = R.string.onboarding_congrats_content
        var buttonTextRes = R.string.onboarding_congrats_leave

        Timber.tag("EN9530_DEBUG").d(
            "configureOnboardingView: goal=${viewModel.user?.goal} " +
                    "isUserTypeAlone=${viewModel.user?.isUserTypeAlone} " +
                    "EnhancedOnboarding.preference=${EnhancedOnboarding.preference} " +
                    "categoriesList=$categoriesList"
        )

        // Même ordre pour tous les profils ; le profil "solliciter" (préférence contribution ou personne isolée)
        // voit seulement la variante « demande » de l'écran both_actions (il ne peut que solliciter, jamais contribuer)
        val screen = resolveOnboardingEndScreen(
            involvements = categoriesList,
            isAskingProfile = viewModel.isAskingProfile(),
            haveEvent = haveEvent,
        )
        when (screen) {
            OnboardingEndScreen.ASK_HELP -> {
                titleRes = R.string.onboarding_start_action_ask_title
                contentRes = R.string.onboarding_start_action_ask_content
                buttonTextRes = R.string.onboarding_start_action_ask_button
                binding.buttonSkip.setText(R.string.onboarding_start_action_ask_skip)
            }
            OnboardingEndScreen.DEFAULT -> Unit
            OnboardingEndScreen.BOTH_ACTIONS -> {
                titleRes = R.string.onboarding_start_action_title
                contentRes = R.string.onboarding_start_action_content
                buttonTextRes = R.string.onboarding_start_action_button
            }
            OnboardingEndScreen.OUTINGS_WITH_EVENTS -> {
                showOutingsWithEventsContent()
                titleRes = R.string.onboarding_experience_event_title
                contentRes = R.string.onboarding_experience_event_content
                buttonTextRes = R.string.onboarding_experience_event_button
                binding.buttonSkip.setText(R.string.onboarding_experience_event_skip)
            }
            OnboardingEndScreen.OUTINGS_WITHOUT_EVENTS -> {
                titleRes = R.string.onboarding_no_event_title
                contentRes = R.string.onboarding_no_event_content
                buttonTextRes = R.string.onboarding_no_event_button
            }
            OnboardingEndScreen.RESOURCES -> {
                titleRes = R.string.onboarding_experience_resource_title
                contentRes = R.string.onboarding_experience_resource_content
                buttonTextRes = R.string.onboarding_experience_resource_button
            }
            OnboardingEndScreen.NEIGHBORHOODS -> {
                titleRes = R.string.onboarding_ready_action_title
                contentRes = R.string.onboarding_ready_action_content
                buttonTextRes = R.string.onboarding_ready_action_button
            }
            // Aucun involvement connu : ni texte ni catégorie ne sont modifiés (contenu par défaut du layout)
            OnboardingEndScreen.UNKNOWN -> Unit
        }
        category = screen.category
        if (screen != OnboardingEndScreen.UNKNOWN) {
            binding.tvTitle.setText(titleRes)
            binding.tvDescription.setText(contentRes)
            binding.buttonStart.setText(buttonTextRes)
        }

        Timber.tag("EN9530_DEBUG")
            .d("configureOnboardingView: resolved category=$category titleRes=${resources.getResourceEntryName(titleRes)}")
    }

    companion object {
        /** Remplace l'appel réseau des événements dans les tests instrumentés ; toujours `null` en production. */
        @VisibleForTesting
        var eventsPageFetcherOverride: ((page: Int, interests: String, onResult: (List<Events>?) -> Unit) -> Unit)? = null
    }

}
