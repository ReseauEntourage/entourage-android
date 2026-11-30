package social.entourage.android.home

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.animation.doOnEnd
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.core.content.res.ResourcesCompat
import androidx.core.net.toUri
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.firebase.messaging.FirebaseMessaging
import social.entourage.android.BuildConfig
import social.entourage.android.EntourageApplication
import social.entourage.android.MainActivity
import social.entourage.android.MainPresenter
import social.entourage.android.R
import social.entourage.android.actions.ActionsPresenter
import social.entourage.android.api.model.Action
import social.entourage.android.api.model.ActionSectionFilters
import social.entourage.android.api.model.EventActionLocationFilters
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Group
import social.entourage.android.api.model.Pedago
import social.entourage.android.api.model.Summary
import social.entourage.android.api.model.SummaryAction
import social.entourage.android.api.model.User
import social.entourage.android.databinding.FragmentHomeBinding
import social.entourage.android.discussions.DetailConversationActivity
import social.entourage.android.discussions.DiscussionsPresenter
import social.entourage.android.enhanced_onboarding.EnhancedOnboarding
import social.entourage.android.guide.GDSMainActivity
import social.entourage.android.home.chatbot.ChatBotBottomSheet
import social.entourage.android.home.pedago.OnItemClick
import social.entourage.android.home.pedago.PedagoDetailActivity
import social.entourage.android.home.pedago.PedagoListActivity
import social.entourage.android.notifications.InAppNotificationsActivity
import social.entourage.android.notifications.NotificationActionManager
import social.entourage.android.notifications.NotificationDemandActivity
import social.entourage.android.onboarding.onboard.OnboardingStartActivity
import social.entourage.android.onboarding.onboard.OnboardingZoneChoiceActivity
import social.entourage.android.profile.MyProfileFullActivity
import social.entourage.android.tools.log.AnalyticsEvents
import social.entourage.android.suggestion.HomeSuggestionSection
import social.entourage.android.suggestion.HomeSuggestionViewModel
import social.entourage.android.suggestion.SuggestionFeature
import social.entourage.android.tools.updatePaddingTopForEdgeToEdge
import social.entourage.android.tools.utils.Const
import social.entourage.android.tools.utils.CustomAlertDialog
import social.entourage.android.tools.utils.fcmTokenTask
import social.entourage.android.tools.utils.overrideTransitionCompat
import social.entourage.android.tools.view.WebViewFragment
import social.entourage.android.user.UserPresenter
import timber.log.Timber

class HomeFragment : Fragment(), OnHomeChangeLocationUpdate {

    private lateinit var binding: FragmentHomeBinding
    private lateinit var homePresenter: HomePresenter
    private val userPresenter: UserPresenter by lazy { UserPresenter() }
    private val discussionsPresenter: DiscussionsPresenter by lazy { DiscussionsPresenter() }
    private lateinit var mainPresenter: MainPresenter
    private var pageEvent = 0
    private var nbOfItemForHozrizontalList = 10
    private var nbOfItemForVerticalList = 3
    private var currentFilters = EventActionLocationFilters()
    private var currentSectionsFilters = ActionSectionFilters()
    private var user: User? = null
    private val NEW_MARGIN = 10
    private val DEFAULT_MARGIN = 80
    private var isAnimating = false
    private var pedagoItemForCreateEvent: Pedago? = null
    private var pedagoItemForCreateGroup: Pedago? = null
    private var totalchecksum = 0
    private var isActionEmpty = false
    private var isContribution = false
    private lateinit var actionsPresenter: ActionsPresenter

    private val nationalGroupsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                markWelcomeJourneyStepCompleted(2)
                showGroupsSnackbar()
                homePresenter.getSummary()
            }
        }

    private val activityResultLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    // Bouncing heart
    private var heartX = 0f
    private var heartY = 0f
    private var heartVx = 6f
    private var heartVy = 5f
    private var heartHandler: android.os.Handler? = null
    private val heartRunnable = object : Runnable {
        override fun run() {
            if (!isAdded) return
            val handler = heartHandler ?: return
            val heart = binding.bouncingHeart
            if (heart.visibility != View.VISIBLE) return

            val parent = heart.parent as? View ?: return
            val maxX = parent.width - heart.width.coerceAtLeast(1)
            val maxY = parent.height - heart.height.coerceAtLeast(1)

            if (maxX <= 0 || maxY <= 0) {
                handler.postDelayed(this, 100)
                return
            }

            heartX += heartVx
            heartY += heartVy

            if (heartX <= 0f) { heartX = 0f; heartVx = -heartVx }
            if (heartX >= maxX) { heartX = maxX.toFloat(); heartVx = -heartVx }
            if (heartY <= 0f) { heartY = 0f; heartVy = -heartVy }
            if (heartY >= maxY) { heartY = maxY.toFloat(); heartVy = -heartVy }

            heart.x = heartX
            heart.y = heartY
            handler.postDelayed(this, 16)
        }
    }

    // Variables pour la vidéo
    private var welcomeVideoUrl: String? = null
    private var welcomeVideoHtml: String? = null
    private var currentVideoWebView: android.webkit.WebView? = null // Permet d'injecter la vidéo une fois reçue

    // Adapters
    private lateinit var concatAdapter: ConcatAdapter

    // Welcome Journey
    private lateinit var welcomeJourneyAdapter: HomeWelcomeJourneyAdapter
    private val homeSkeletonAdapter = HomeSkeletonAdapter()
    private var completedJourneySteps = mutableSetOf<Int>()
    private var lastSummary: Summary? = null
    private var inactivityCheckedForUserId: Int? = null
    private var debugJourneyForced = false
    private var debugJourneyPanel: View? = null
    private var debugJourneyTable: TextView? = null
    private var debugLastAction: String? = null

    // Sensibilisation (Initial Pedago)
    private lateinit var initialPedagoHeaderAdapter: HomeSectionHeaderAdapter
    private lateinit var homeInitialPedagoAdapter: HomeInitialPedagoAdapter
    private lateinit var initialPedagoWrapperAdapter: HomeHorizontalWrapperAdapter

    // Actions
    private lateinit var actionHeaderAdapter: HomeSectionHeaderAdapter
    private lateinit var homeActionAdapter: HomeActionAdapter
    private lateinit var actionWrapperAdapter: HomeHorizontalWrapperAdapter
    private lateinit var actionButtonAdapter: HomeSectionButtonAdapter

    // Events
    private lateinit var eventHeaderAdapter: HomeSectionHeaderAdapter
    private lateinit var homeEventAdapter: HomeEventAdapter
    private lateinit var eventWrapperAdapter: HomeHorizontalWrapperAdapter
    private lateinit var eventButtonAdapter: HomeSectionButtonAdapter

    // Groups
    private lateinit var groupHeaderAdapter: HomeSectionHeaderAdapter
    private lateinit var homeGroupAdapter: HomeGroupAdapter
    private lateinit var groupWrapperAdapter: HomeHorizontalWrapperAdapter
    private lateinit var groupButtonAdapter: HomeSectionButtonAdapter

    // Tools
    private lateinit var homeToolsAdapter: HomeToolsAdapter

    // Pedago
    private lateinit var pedagoHeaderAdapter: HomeSectionHeaderAdapter
    private lateinit var homePedagoAdapter: HomePedagoAdapter

    // Suggestions
    private lateinit var homeSuggestionConnectionAdapter: HomeSuggestionConnectionAdapter
    private lateinit var homeSuggestionNextStepAdapter: HomeSuggestionNextStepAdapter
    private var suggestionSection: HomeSuggestionSection? = null

    // Gère uniquement le cycle de vie du fragment pour ne pas lancer plusieurs popups en même temps
    private var hasRunEntryGating = false

    private val userObserver = Observer<User> {
        updateUser(it)
        runHomeEntryGatingIfNeeded()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(this) {
            if (childFragmentManager.backStackEntryCount > 0) {
                childFragmentManager.popBackStack()
            } else if (parentFragmentManager.backStackEntryCount > 0) {
                parentFragmentManager.popBackStack()
            } else {
                requireActivity().finish()
            }
        }
    }

    private fun showCongratDialog(summary: Summary) {
        if (!isAdded) return
        val dialog = HomeCongratPopFragment.newInstance()
        dialog.show(parentFragmentManager, HomeCongratPopFragment.TAG)
    }

    internal fun handleWelcomeJourneyState(summary: Summary) {
        if (!::welcomeJourneyAdapter.isInitialized) return
        lastSummary = summary

        val currentUser = EntourageApplication.me(requireContext())

        // Sécurité pour réinitialiser l'état local si l'utilisateur s'est déconnecté/reconnecté avec un autre compte
        if (currentUser?.id != currentUserIdForJourney) {
            hasInitiallyCompletedAll = null
            currentUserIdForJourney = currentUser?.id
        }

        // Mode debug (appui long sur le logo) : on affiche le parcours quoi qu'il arrive
        val forced = BuildConfig.DEBUG && debugJourneyForced

        // Récupération des informations de validation via le WS uniquement
        val events = (if (BuildConfig.DEBUG) summaryEventsOverride else null) ?: summary.events
        // Un faux summary injecté (debug / tests) l'emporte sur l'état du back
        val journey = if (BuildConfig.DEBUG && summaryEventsOverride != null) null else summary.onboardingJourney
        // Le back porte l'état du parcours (retrait, étapes) : il fait foi, les règles locales ne servent qu'en repli
        val serverDriven = WelcomeJourneyServerState.isServerDriven(journey)
        val states = WelcomeJourneyStep.statesOf(events, journey)
        // Parcours "résolu" : chaque étape est faite ou passée
        val allResolved = states.all { it != WelcomeJourneyState.TODO }

        if (!serverDriven && !forced && currentUser?.id != null && currentUser.partner == null &&
            !isWelcomeJourneyHidden(currentUser.id) && inactivityCheckedForUserId != currentUser.id
        ) {
            inactivityCheckedForUserId = currentUser.id
            if (autoSkipAfterInactivity(currentUser.id, states)) return
        }

        if (!forced) {
            // Règle 1: Masquer si l'utilisateur est partenaire
            if (currentUser?.partner != null) {
                welcomeJourneyAdapter.setVisible(false)
                return
            }

            // Règle serveur : parcours retiré par le back (terminé, masqué, inactivité, plafond), définitif
            if (serverDriven && WelcomeJourneyServerState.isRemoved(journey)) {
                if (WelcomeJourneyServerState.shouldCongratulateOnRemoval(journey, states, journeyShownThisSession)) {
                    showCongratDialog(summary)
                }
                journeyShownThisSession = false
                welcomeJourneyAdapter.setVisible(false)
                return
            }

            // Règle 1 bis: Masqué manuellement par l'utilisateur ("Masquer le parcours")
            if (isWelcomeJourneyHidden(currentUser?.id)) {
                // Le back ne le sait pas encore (appel échoué) : on le lui redit une fois par session
                if (serverDriven && currentUser?.id != null && hideSyncedForUserId != currentUser.id) {
                    hideSyncedForUserId = currentUser.id
                    WelcomeJourneyApi.hideHandler { success ->
                        if (success && isAdded) suggestionSection?.onJourneyRemovedOnServer()
                    }
                }
                welcomeJourneyAdapter.setVisible(false)
                return
            }

            // Règle 2: Initialisation du companion object au premier passage
            if (hasInitiallyCompletedAll == null) {
                hasInitiallyCompletedAll = allResolved
            }

            // Règle 3: Si tout était fait ou passé dès le lancement de l'application, on masque tout complètement
            if (hasInitiallyCompletedAll == true) {
                welcomeJourneyAdapter.setVisible(false)
                return
            }

            // Règle 4: Plus aucune étape à faire mais au moins une passée : pas de félicitations, on masque tout
            if (allResolved && states.any { it == WelcomeJourneyState.SKIPPED }) {
                welcomeJourneyAdapter.setVisible(false)
                return
            }
        }

        // Sinon on affiche le composant et on met à jour les données
        journeyShownThisSession = true
        welcomeJourneyAdapter.setVisible(true)
        welcomeJourneyAdapter.updateStates(states)

        // Détection du moment où les 4 étapes sont faites (une étape passée ne déclenche pas la célébration)
        val previouslyResolvedSize = completedJourneySteps.size
        completedJourneySteps.clear()
        states.forEachIndexed { i, state -> if (state == WelcomeJourneyState.DONE) completedJourneySteps.add(i + 1) }

        // Si on vient juste de finir les 4 étapes (n'était pas à 4 avant)
        if (allResolved && previouslyResolvedSize < 4 && !forced) {
            showCongratDialog(summary)
        }
        refreshDebugJourneyPanel()
    }

    /**
     * Date de dernière connexion stockée en local (SharedPreferences). Si elle remonte à 14 jours
     * ou plus, on passe toutes les étapes encore à faire. Retourne true si le parcours est masqué.
     */
    private fun autoSkipAfterInactivity(userId: Int, states: List<WelcomeJourneyState>): Boolean {
        val prefs = EntourageApplication.get().sharedPreferences
        val key = welcomeJourneyLastConnectionKey(userId)
        val now = System.currentTimeMillis()
        val last = prefs.getLong(key, 0L)
        prefs.edit { putLong(key, now) }
        if (!WelcomeJourneyInactivity.shouldAutoSkip(last, now)) return false

        val todo = WelcomeJourneyStep.entries.filter { states[it.index - 1] == WelcomeJourneyState.TODO }
        if (todo.isEmpty()) return false
        // On masque pour cette session : le parcours est considéré comme résolu
        hasInitiallyCompletedAll = true
        welcomeJourneyAdapter.setVisible(false)
        todo.forEach { step ->
            WelcomeJourneyApi.skipHandler(step) { success ->
                if (isAdded && success) markStepSkippedLocally(step)
            }
        }
        return true
    }

    private fun isWelcomeJourneyHidden(userId: Int?): Boolean =
        userId != null && EntourageApplication.get().sharedPreferences
            .getBoolean(welcomeJourneyHiddenKey(userId), false)

    private fun onWelcomeJourneySkip(stepIndex: Int) {
        val step = WelcomeJourneyStep.fromIndex(stepIndex) ?: return
        AnalyticsEvents.logEvent(AnalyticsEvents.ACTION__HOME__WELCOME_JOURNEY_SKIP_STEP)
        debugLastAction = "Passer étape $stepIndex → POST ${step.apiStep}…"
        refreshDebugJourneyPanel()
        WelcomeJourneyApi.skipHandler(step) { success ->
            if (!isAdded) return@skipHandler
            if (success) {
                markStepSkippedLocally(step)
                debugLastAction = "Passer étape $stepIndex → OK (${step.skippedEvent})"
                // Le summary du serveur fait foi, sauf si un faux summary est injecté (debug / tests)
                if (!(BuildConfig.DEBUG && summaryEventsOverride != null)) homePresenter.getSummary()
            } else {
                debugLastAction = "Passer étape $stepIndex → ÉCHEC"
                android.widget.Toast.makeText(requireContext(), R.string.error_generic, android.widget.Toast.LENGTH_SHORT).show()
            }
            refreshDebugJourneyPanel()
        }
    }

    /** Mise à jour optimiste : l'étape apparaît "Passée" sans attendre le rechargement du summary. */
    private fun markStepSkippedLocally(step: WelcomeJourneyStep) {
        val summary = lastSummary ?: return
        if (BuildConfig.DEBUG && summaryEventsOverride != null) {
            summaryEventsOverride = summaryEventsOverride!! + step.skippedEvent
        } else {
            summary.events = ((summary.events ?: mutableListOf()) + step.skippedEvent).toMutableList()
            WelcomeJourneyServerState.withSkipped(summary.onboardingJourney, step.apiStep)
        }
        handleWelcomeJourneyState(summary)
    }

    private fun showWelcomeJourneyMenu(anchor: View) {
        val popup = android.widget.PopupMenu(requireContext(), anchor)
        popup.menu.add(0, MENU_HIDE_JOURNEY, 0, R.string.welcome_journey_hide_menu)
        popup.setOnMenuItemClickListener {
            if (it.itemId == MENU_HIDE_JOURNEY) showHideWelcomeJourneyConfirmation()
            true
        }
        popup.show()
    }

    private fun showHideWelcomeJourneyConfirmation() {
        if (!isAdded) return
        val dialog = BottomSheetDialog(requireContext(), R.style.AppBottomSheetDialogTheme)
        val view = layoutInflater.inflate(R.layout.dialog_hide_welcome_journey, null)
        dialog.setContentView(view)
        view.findViewById<View>(R.id.btn_hide_cancel).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btn_hide_confirm).setOnClickListener {
            AnalyticsEvents.logEvent(AnalyticsEvents.ACTION__HOME__WELCOME_JOURNEY_HIDE)
            EntourageApplication.me(requireContext())?.id?.let { id ->
                EntourageApplication.get().sharedPreferences.edit {
                    putBoolean(welcomeJourneyHiddenKey(id), true)
                }
            }
            welcomeJourneyAdapter.setVisible(false)
            // Le back garde la raison « masqué » (survit à la réinstallation) ; en cas d'échec le masquage local reste
            WelcomeJourneyApi.hideHandler { success ->
                if (success) {
                    hideSyncedForUserId = EntourageApplication.get().me()?.id
                    if (isAdded) suggestionSection?.onJourneyRemovedOnServer()
                }
            }
            debugLastAction = "Parcours masqué"
            refreshDebugJourneyPanel()
            dialog.dismiss()
        }
        dialog.show()
        dialog.behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
    }

    // ---- Debug : appui long sur le logo de la home (jamais en prod) ----

    private fun showDebugJourney() {
        debugJourneyForced = true
        // Parcours vierge : aucune étape faite ni passée, le vrai summary est ignoré
        summaryEventsOverride = emptyList()
        debugLastAction = "Parcours vierge lancé"
        if (lastSummary == null) lastSummary = Summary()
        lastSummary?.let { handleWelcomeJourneyState(it) }
        val offset = concatAdapter.adapters.takeWhile { it !== welcomeJourneyAdapter }.sumOf { it.itemCount }
        binding.rvHome.scrollToPosition(offset)
        showDebugJourneyPanel()
        refreshDebugJourneyPanel()
    }

    private fun showDebugJourneyPanel() {
        if (debugJourneyPanel != null) return
        val content = requireActivity().findViewById<ViewGroup>(android.R.id.content)
        val density = resources.displayMetrics.density
        val panel = android.widget.LinearLayout(requireContext()).apply {
            tag = "debug_journey_panel"
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(235, 30, 30, 30))
            val pad = (10 * density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val table = TextView(requireContext()).apply {
            tag = "debug_journey_table"
            setTextColor(Color.WHITE)
            textSize = 11f
            typeface = android.graphics.Typeface.MONOSPACE
        }
        val close = TextView(requireContext()).apply {
            text = "✕ fermer le debug"
            setTextColor(Color.parseColor("#FF9739"))
            textSize = 12f
            setOnClickListener {
                debugJourneyForced = false
                summaryEventsOverride = null
                content.removeView(panel)
                debugJourneyPanel = null
                debugJourneyTable = null
                lastSummary?.let { handleWelcomeJourneyState(it) }
            }
        }
        panel.addView(table)
        panel.addView(close)
        content.addView(
            panel,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            ).apply { topMargin = (140 * density).toInt() }
        )
        debugJourneyPanel = panel
        debugJourneyTable = table
    }

    private fun refreshDebugJourneyPanel() {
        val table = debugJourneyTable ?: return
        val events = (if (BuildConfig.DEBUG) summaryEventsOverride else null) ?: lastSummary?.events
        val labels = listOf("Vidéo", "Groupe national", "Visio équipe", "Papotages")
        val sb = StringBuilder("DEBUG parcours de bienvenue\n")
        WelcomeJourneyStep.entries.forEach { step ->
            val state = step.stateOf(events)
            sb.append("${step.index} ${labels[step.index - 1].padEnd(15)} $state\n")
        }
        sb.append("Événements : ${events?.filter { it.startsWith("onboarding") }?.size ?: 0}\n")
        sb.append("Dernière action : ${debugLastAction ?: "-"}")
        table.text = sb.toString()
    }

    private fun handleWelcomeJourneyClick(stepIndex: Int) {
        debugLastAction = "Clic étape $stepIndex → " + when (stepIndex) {
            1 -> "vidéo de bienvenue"
            2 -> "NationalGroupsActivity"
            3 -> "WelcomeEventsListActivity(welcome)"
            else -> "page événements"
        }
        refreshDebugJourneyPanel()
        when (stepIndex) {
            1 -> showVideoModal()
            2 -> showNationalGroupsActivity()
            3 -> {
                val intent = Intent(requireContext(), social.entourage.android.events.list.WelcomeEventsListActivity::class.java)
                intent.putExtra("TYPE", "welcome")
                startActivity(intent)
            }
            // Étape « premier événement » : page événements classique, sans filtre
            4 -> (requireActivity() as? MainActivity)?.goEvent()
        }
    }

    private fun showNationalGroupsActivity() {
        if (!isAdded) return
        
        val intent = Intent(requireContext(), NationalGroupsActivity::class.java)
        nationalGroupsLauncher.launch(intent)
        requireActivity().overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    private fun showGroupsSnackbar() {
        if (!isAdded) return
        val snackbar = com.google.android.material.snackbar.Snackbar.make(
            binding.root,
            "Vos groupes sont accessibles dans l'onglet Groupes",
            com.google.android.material.snackbar.Snackbar.LENGTH_LONG
        )
        snackbar.setAction("Voir") {
            // Naviguer vers l'onglet Groupes
            (requireActivity() as? MainActivity)?.navigateToGroupsTab()
        }
        snackbar.show()
    }

    private fun markWelcomeJourneyStepCompleted(stepIndex: Int) {
        // Cette méthode sera implémentée pour marquer une étape comme complétée
        // Pour l'instant, on rafraîchit juste l'état
        homePresenter.getSummary()
    }

    fun showVideoModal() {
        if (!isAdded) return
        val bottomSheetDialog = BottomSheetDialog(requireContext(), R.style.AppBottomSheetDialogTheme)
        val view = layoutInflater.inflate(R.layout.dialog_welcome_video, null)
        bottomSheetDialog.setContentView(view)

        val bottomSheet = bottomSheetDialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
        bottomSheet?.let {
            val behavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(it)
            behavior.skipCollapsed = true
            behavior.state = com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
        }

        val btnContinue = view.findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_continue)
        val webView = view.findViewById<android.webkit.WebView>(R.id.webview_video)
        val ivClose = view.findViewById<android.widget.ImageView>(R.id.iv_close)

        // On sauvegarde la référence pour que l'observer puisse injecter la vidéo à la réception
        currentVideoWebView = webView

        ivClose?.setOnClickListener {
            bottomSheetDialog.dismiss()
        }

        var countDownTimer: android.os.CountDownTimer? = null
        btnContinue?.isEnabled = false

        // On intercepte la fermeture de la modale pour forcer la mise à jour
        bottomSheetDialog.setOnDismissListener {
            countDownTimer?.cancel()
            webView?.destroy()
            currentVideoWebView = null // On libère la mémoire
            // On appelle DIRECTEMENT getSummary() pour que l'adapter se mette à jour instantanément
            homePresenter.getSummary()
        }

        webView?.settings?.javaScriptEnabled = true
        webView?.webChromeClient = android.webkit.WebChromeClient()

        // Si on a déjà l'url en cache (suite à une ouverture précédente dans la même session), on charge notre HTML clean
        if (!welcomeVideoUrl.isNullOrBlank()) {
            webView?.let { loadCleanVideo(it, welcomeVideoUrl!!) }
        }

        // C'est cet appel qui valide la ressource côté backend et télécharge les URLs de la vidéo
        homePresenter.getWelcomeResource()

        btnContinue?.setOnClickListener {
            // Le dismiss va déclencher le setOnDismissListener
            bottomSheetDialog.dismiss()
        }

        bottomSheetDialog.show()

        val originalText = btnContinue?.text?.toString() ?: ""
        countDownTimer = object : android.os.CountDownTimer(5000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                if (!isAdded) return
                val secondsRemaining = millisUntilFinished / 1000 + 1
                btnContinue?.text = "$originalText ($secondsRemaining)"
            }

            override fun onFinish() {
                if (!isAdded) return
                btnContinue?.text = originalText
                btnContinue?.isEnabled = true
            }
        }.start()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        totalchecksum = 0
        hasRunEntryGating = false
        binding = FragmentHomeBinding.inflate(layoutInflater)

        // CORRECTION: On laisse le header visible pour qu'il prenne sa place tout de suite
        binding.homeHeader.visibility = View.VISIBLE

        mainPresenter = MainPresenter(requireActivity() as MainActivity)
        binding.progressBar.visibility = View.GONE
        homePresenter = ViewModelProvider(requireActivity()).get(HomePresenter::class.java)
        actionsPresenter = ViewModelProvider(requireActivity()).get(ActionsPresenter::class.java)

        setupAdapters()
        setupRecyclerView()

        AnalyticsEvents.logEvent(AnalyticsEvents.View__Home)
        if (EnhancedOnboarding.shouldNotDisplayCampain != true) {
            AnalyticsEvents.logEvent(AnalyticsEvents.home_activate_firebase_message)
        }

        setObservations()
        setNotifButton()
        setProfileButton()
        setRecyclerViewScrollListener()
        checkNotificationStatus()
        increaseCounter()
        updatePaddingTopForEdgeToEdge(binding.homeHeader)

        binding.chatbotButton.setOnClickListener {
            ChatBotBottomSheet().show(parentFragmentManager, "chatbot")
        }

        return binding.root
    }

    private fun setupAdapters() {
        val viewPool = RecyclerView.RecycledViewPool()

        setupWelcomeJourneyAdapter()
        setupInitialPedagoAdapter(viewPool)
        setupActionAdapter(viewPool)
        setupEventAdapter(viewPool)
        setupGroupAdapter(viewPool)
        setupToolsAdapter()
        setupPedagoAdapter()
        setupSuggestionsAdapters()
    }

    private fun setupWelcomeJourneyAdapter() {
        welcomeJourneyAdapter = HomeWelcomeJourneyAdapter(
            requireContext(),
            onStepClick = { stepIndex -> handleWelcomeJourneyClick(stepIndex) },
            onSkipClick = { stepIndex -> onWelcomeJourneySkip(stepIndex) },
            onMoreClick = { anchor -> showWelcomeJourneyMenu(anchor) }
        )
    }

    private fun setupInitialPedagoAdapter(viewPool: RecyclerView.RecycledViewPool) {
        initialPedagoHeaderAdapter = HomeSectionHeaderAdapter()
        homeInitialPedagoAdapter = HomeInitialPedagoAdapter(object : OnItemClick {
            override fun onItemClick(pedagogicalContent: Pedago) {
                if (pedagogicalContent.html != null && pedagogicalContent.id != null) {
                    val intent = Intent(requireActivity(), PedagoDetailActivity::class.java)
                    intent.putExtra(Const.ID, pedagogicalContent.id)
                    PedagoDetailActivity.setPedagoId(pedagogicalContent.id)
                    requireActivity().startActivity(intent)
                    requireActivity().overrideTransitionCompat(
                        R.anim.slide_in_right,
                        R.anim.slide_out_left
                    )
                }
            }
        })
        initialPedagoWrapperAdapter = HomeHorizontalWrapperAdapter(homeInitialPedagoAdapter, viewPool)
    }

    private fun setupActionAdapter(viewPool: RecyclerView.RecycledViewPool) {
        actionHeaderAdapter = HomeSectionHeaderAdapter()
        homeActionAdapter = HomeActionAdapter(false)
        actionWrapperAdapter = HomeHorizontalWrapperAdapter(homeActionAdapter, viewPool)
        actionButtonAdapter = HomeSectionButtonAdapter {
            AnalyticsEvents.logEvent(AnalyticsEvents.Action_Home_Demand_All)
            (requireActivity() as? MainActivity)?.goDemand()
        }
    }

    private fun setupEventAdapter(viewPool: RecyclerView.RecycledViewPool) {
        eventHeaderAdapter = HomeSectionHeaderAdapter()
        homeEventAdapter = HomeEventAdapter(requireContext())
        eventWrapperAdapter = HomeHorizontalWrapperAdapter(homeEventAdapter, viewPool)
        eventButtonAdapter = HomeSectionButtonAdapter {
            AnalyticsEvents.logEvent(AnalyticsEvents.Action_Home_Event_All)
            (requireActivity() as? MainActivity)?.goEvent()
        }
    }

    private fun setupGroupAdapter(viewPool: RecyclerView.RecycledViewPool) {
        groupHeaderAdapter = HomeSectionHeaderAdapter()
        homeGroupAdapter = HomeGroupAdapter()
        groupWrapperAdapter = HomeHorizontalWrapperAdapter(homeGroupAdapter, viewPool)
        groupButtonAdapter = HomeSectionButtonAdapter {
            AnalyticsEvents.logEvent(AnalyticsEvents.Action_Home_Group_All)
            val mainActivity = (requireActivity() as? MainActivity)
            mainActivity?.setGoDiscoverGroupFromDeepL(true)
            mainActivity?.goGroup()
        }
    }

    private fun setupToolsAdapter() {
        homeToolsAdapter = HomeToolsAdapter(requireContext(),
            onMapClick = {
                AnalyticsEvents.logEvent(AnalyticsEvents.Action__Home__Map)
                val intent = Intent(requireContext(), GDSMainActivity::class.java)
                intent.putExtra(GDSMainActivity.EXTRA_AIR_CONDITIONED, false)
                activityResultLauncher.launch(intent)
            },
            onPedagoClick = {
                AnalyticsEvents.logEvent(AnalyticsEvents.Action__Home__Pedago)
                val intent = Intent(requireActivity(), PedagoListActivity::class.java)
                requireContext().startActivity(intent)
                requireActivity().overrideTransitionCompat(
                    R.anim.slide_in_right,
                    R.anim.slide_out_left
                )
            },
            onCharterClick = {
                val urlString = if (BuildConfig.DEBUG) {
                    "https://preprod.entourage.social/app/resources/87203debda8b"
                } else {
                    "https://www.entourage.social/app/resources/eMU_InNSSJbE"
                }

                try {
                    val intent = Intent(Intent.ACTION_VIEW, urlString.toUri())
                    startActivity(intent)
                } catch (_: Exception) {
                }
            },
            onDonateClick = {
                AnalyticsEvents.logEvent(AnalyticsEvents.Click_Home_Donation_Banner)
                try {
                    val intent = Intent(Intent.ACTION_VIEW, "http://don.entourage.social/?cid=97".toUri())
                    startActivity(intent)
                } catch (_: Exception) {
                }
            }
        )
    }

    private fun setupPedagoAdapter() {
        pedagoHeaderAdapter = HomeSectionHeaderAdapter()
        // Masqué tant que handlePedago() n'a pas confirmé qu'il y a des contenus à découvrir.
        pedagoHeaderAdapter.update(getString(R.string.home_title_discover_contents), null, false)
        homePedagoAdapter = HomePedagoAdapter(object : OnItemClick {
            override fun onItemClick(pedagogicalContent: Pedago) {
                if (pedagogicalContent.html != null && pedagogicalContent.id != null) {
                    val intent = Intent(requireActivity(), PedagoDetailActivity::class.java)
                    intent.putExtra(Const.ID, pedagogicalContent.id)
                    PedagoDetailActivity.setPedagoId(pedagogicalContent.id)
                    requireActivity().startActivity(intent)
                    requireActivity().overrideTransitionCompat(
                        R.anim.slide_in_right,
                        R.anim.slide_out_left
                    )
                }
            }
        })
    }

    private fun setupSuggestionsAdapters() {
        if (SuggestionFeature.ENABLED) {
            suggestionSection = HomeSuggestionSection(
                fragment = this,
                viewModel = ViewModelProvider(requireActivity())[HomeSuggestionViewModel::class.java],
                snackbarAnchor = binding.root,
                onSayHello = { userId -> discussionsPresenter.createOrGetConversation(userId.toString()) },
            ).also {
                it.start()
                it.setSuppressed(welcomeJourneyAdapter.isShown)
                welcomeJourneyAdapter.onVisibilityChanged = { journeyVisible -> suggestionSection?.setSuppressed(journeyVisible) }
            }
        }
        homeSuggestionConnectionAdapter = HomeSuggestionConnectionAdapter(
            onActionClicked = { suggestion ->
                suggestion.suggestedUserInfo?.id?.let { userId ->
                    discussionsPresenter.createOrGetConversation(userId.toString())
                }
                homePresenter.dismissSuggestion(suggestion.id, "actioned")
                homeSuggestionConnectionAdapter.setSuggestion(null)
            },
            onDismissClicked = { suggestion ->
                homePresenter.dismissSuggestion(suggestion.id, "dismissed")
                homeSuggestionConnectionAdapter.setSuggestion(null)
            }
        )

        homeSuggestionNextStepAdapter = HomeSuggestionNextStepAdapter(
            onActionClicked = { suggestion ->
                homePresenter.dismissSuggestion(suggestion.id, "actioned")
                homeSuggestionNextStepAdapter.setSuggestion(null)
                suggestion.suggestedEntourageInfo?.id?.let { entourageId ->
                    when (suggestion.suggestedAction) {
                        "join_event" -> {
                            startActivity(
                                Intent(
                                    requireContext(),
                                    social.entourage.android.events.details.feed.EventFeedActivity::class.java
                                ).putExtra(Const.EVENT_ID, entourageId)
                            )
                        }
                        else -> {}
                    }
                }
            },
            onDismissClicked = { suggestion ->
                homePresenter.dismissSuggestion(suggestion.id, "dismissed")
                homeSuggestionNextStepAdapter.setSuggestion(null)
            }
        )
    }

    private fun setupRecyclerView() {
        val config = ConcatAdapter.Config.Builder()
            .setIsolateViewTypes(true)
            .build()


        concatAdapter = ConcatAdapter(
            config,
            homeSkeletonAdapter
        )

        binding.rvHome.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = concatAdapter
            itemAnimator = null
            visibility = View.VISIBLE
        }

    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        user = EntourageApplication.me(activity)
        updateAvatar()
        userPresenter.user.observe(viewLifecycleOwner, userObserver)

        if (BuildConfig.DEBUG) {
            // Clic sur le logo : lance le parcours de bienvenue vierge (faux summary sans événement)
            // avec un tableau d'état de test, pour vérifier chaque étape sans toucher au compte.
            binding.ivLogoHome.setOnClickListener { showDebugJourney() }
        }

        if (MainActivity.shouldLaunchOnboarding) {
            MainActivity.shouldLaunchOnboarding = false
        }
    }

    override fun onResume() {
        super.onResume()
        resetFilter()
        callToInitHome()
        suggestionSection?.onResume()
        actionsPresenter.getUnreadCount()
        sendUserDiscussionStatus()

        val mainActivity = requireActivity() as? MainActivity
        if (mainActivity?.getFromDeepLGoWelcomeVideo() == true) {
            mainActivity.setGoWelcomeVideoFromDeepL(false)
            showVideoModal()
        }
    }

    override fun onDestroyView() {
        heartHandler?.removeCallbacks(heartRunnable)
        heartHandler = null
        userPresenter.user.removeObserver(userObserver)
        suggestionSection = null
        super.onDestroyView()
    }

    private fun startBouncingHeart() {
        if (!isAdded) return
        val heart = binding.bouncingHeart
        val parent = heart.parent as? View ?: return

        heartHandler?.removeCallbacks(heartRunnable)
        if (heartHandler == null) {
            heartHandler = android.os.Handler(android.os.Looper.getMainLooper())
        }

        heartX = (parent.width / 2).toFloat()
        heartY = (parent.height / 3).toFloat()

        heart.visibility = View.VISIBLE
        heart.setOnClickListener { explodeHeart(it) }
        heartHandler?.post(heartRunnable)
    }

    private fun explodeHeart(heart: View) {
        val parent = heart.parent as? ViewGroup ?: return
        val cx = heart.x + heart.width / 2f
        val cy = heart.y + heart.height / 2f
        val particles = listOf("❤️", "💛", "💚", "💙", "💜", "🧡", "✨", "⭐", "🌟")
        repeat(14) { i ->
            val tv = TextView(requireContext()).apply {
                text = particles[i % particles.size]
                textSize = 18f
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            parent.addView(tv)
            tv.x = cx
            tv.y = cy
            val angle = (i * 360f / 14f) * Math.PI.toFloat() / 180f
            val dist = (250..420).random().toFloat()
            val tx = cx + dist * Math.cos(angle.toDouble()).toFloat()
            val ty = cy + dist * Math.sin(angle.toDouble()).toFloat()
            AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(tv, "x", cx, tx),
                    ObjectAnimator.ofFloat(tv, "y", cy, ty),
                    ObjectAnimator.ofFloat(tv, "alpha", 1f, 0f),
                    ObjectAnimator.ofFloat(tv, "scaleX", 0.5f, 1.6f, 0f),
                    ObjectAnimator.ofFloat(tv, "scaleY", 0.5f, 1.6f, 0f)
                )
                duration = 700
                start()
                doOnEnd { parent.removeView(tv) }
            }
        }
        // Pulse du cœur principal
        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(heart, "scaleX", 1f, 1.8f, 0f),
                ObjectAnimator.ofFloat(heart, "scaleY", 1f, 1.8f, 0f),
                ObjectAnimator.ofFloat(heart, "alpha", 1f, 0f)
            )
            duration = 400
            start()
            doOnEnd {
                heart.scaleX = 1f; heart.scaleY = 1f; heart.alpha = 1f
                showCourageBottomSheet()
            }
        }
    }

    private fun showCourageBottomSheet() {
        data class CourageMessage(val text: String, val from: String)
        val messages = listOf(
            CourageMessage("Courage, tu assures !", "Marie"),
            CourageMessage("On croit en toi, continue comme ça !", "Julien"),
            CourageMessage("Tu fais un super boulot, vraiment.", "Sophie"),
            CourageMessage("Petit mot pour se souhaiter du courage !", "Lucas"),
            CourageMessage("T'es fantastique, et on est fier de toi.", "Emma"),
            CourageMessage("Bonne journée, on est tous avec toi !", "Thomas"),
            CourageMessage("Tu illumines la journée des gens autour de toi.", "Camille")
        )
        val msg = messages.random()
        val ctx = requireContext()

        val sheet = BottomSheetDialog(ctx)
        val rootView = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(64, 56, 64, 72)
        }

        rootView.addView(TextView(ctx).apply {
            text = "❤️"
            textSize = 48f
            gravity = Gravity.CENTER
        })
        rootView.addView(TextView(ctx).apply {
            text = "« ${msg.text} »"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#333333"))
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
            setPadding(0, 32, 0, 24)
        })
        rootView.addView(TextView(ctx).apply {
            text = "— ${msg.from}"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#888888"))
            typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.ITALIC)
        })

        sheet.setContentView(rootView)
        sheet.show()
    }

    private fun runHomeEntryGatingIfNeeded() {
        if (!isAdded) return
        if (hasRunEntryGating) return

        val currentUser = user ?: return
        val prefs = EntourageApplication.get().sharedPreferences

        val isZonePopupAlreadyShown = prefs.getBoolean(PREF_GATING_ZONE_SHOWN, false)
        if (!isZonePopupAlreadyShown) {
            val missingGoal = isUserMissingRole(currentUser)
            val missingZone = isUserMissingZone(currentUser)

            if (missingGoal || missingZone) {
                prefs.edit { putBoolean(PREF_GATING_ZONE_SHOWN, true) }
                hasRunEntryGating = true
                presentCriticalOnboarding(currentUser, missingGoal, missingZone)
                return
            }
        }

        val isNotifPopupAlreadyShown = prefs.getBoolean(PREF_GATING_NOTIF_SHOWN, false)
        val areNotificationsEnabled =
            NotificationManagerCompat.from(requireContext()).areNotificationsEnabled()

        updateTokenForNotificationState(areNotificationsEnabled)

        if (!isNotifPopupAlreadyShown) {
            if (!areNotificationsEnabled) {
                prefs.edit { putBoolean(PREF_GATING_NOTIF_SHOWN, true) }
                hasRunEntryGating = true
                presentNotificationDemand()
                return
            }
        }

        val isEnhancedPopupAlreadyShown =
            prefs.getBoolean(PREF_GATING_ENHANCED_ONBOARDING_SHOWN, false)
        val hasCompletedEnhanced = prefs.getBoolean(PREF_ENHANCED_ONBOARDING_COMPLETED, false)

        if (!isEnhancedPopupAlreadyShown && !hasCompletedEnhanced) {
            prefs.edit { putBoolean(PREF_GATING_ENHANCED_ONBOARDING_SHOWN, true) }
            hasRunEntryGating = true
            presentEnhancedOnboardingIntro()
            return
        }

        hasRunEntryGating = true
    }

    private fun presentCriticalOnboarding(user: User, missingGoal: Boolean, missingZone: Boolean) {
        if (missingGoal) {
            OnboardingStartActivity.FRAGMENT_NUMBER = 3
            startActivity(Intent(requireActivity(), OnboardingStartActivity::class.java))
            requireActivity().overrideTransitionCompat(
                R.anim.slide_in_right,
                R.anim.slide_out_left
            )
            return
        }

        if (missingZone) {
            val goal = user.goal
            val typeForZone = when {
                goal.equals(User.USER_GOAL_ASSO, ignoreCase = true) -> OnboardingZoneChoiceActivity.UserType.ASSO
                goal.equals(User.USER_GOAL_ALONE, ignoreCase = true) -> OnboardingZoneChoiceActivity.UserType.BE_ENTOUR
                else -> OnboardingZoneChoiceActivity.UserType.ENTOUR
            }
            startActivity(OnboardingZoneChoiceActivity.newIntent(requireContext(), typeForZone))
            requireActivity().overrideTransitionCompat(
                R.anim.slide_in_right,
                R.anim.slide_out_left
            )
            return
        }
    }

    private fun isUserMissingRole(user: User): Boolean {
        val goal = user.goal
        return goal.isNullOrBlank() || goal == User.USER_GOAL_NONE
    }

    private fun isUserMissingZone(user: User): Boolean {
        val a1 = user.address
        val a2 = user.addressSecondary
        val ok1 = isAddressValid(a1)
        val ok2 = isAddressValid(a2)
        return !(ok1 || ok2)
    }

    private fun isAddressValid(address: User.Address?): Boolean {
        if (address == null) return false
        val hasCoords = address.latitude != 0.0 && address.longitude != 0.0
        val hasLabel = address.displayAddress.isNotBlank()
        val hasPlaceId = !address.googlePlaceId.isNullOrBlank()
        return hasCoords || hasLabel || hasPlaceId
    }

    private fun presentNotificationDemand() {
        val intent = Intent(requireContext(), NotificationDemandActivity::class.java)
        startActivity(intent)
        requireActivity().overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    private fun presentEnhancedOnboardingIntro() {
        val intent = Intent(requireActivity(), EnhancedOnboarding::class.java)
        startActivity(intent)
        requireActivity().overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    private fun updateTokenForNotificationState(allowed: Boolean) {
        if (allowed) {
            sendToken()
        } else {
            deleteToken()
        }
    }

    private fun checkNotificationStatus() {
        val areNotificationsEnabled =
            NotificationManagerCompat.from(requireContext()).areNotificationsEnabled()
        if (areNotificationsEnabled) {
            AnalyticsEvents.logEvent(AnalyticsEvents.has_user_activated_notif)
            FirebaseMessaging.getInstance().fcmTokenTask.addOnSuccessListener { _ ->
                AnalyticsEvents.logEvent(AnalyticsEvents.user_have_notif_and_token)
            }
            FirebaseMessaging.getInstance().fcmTokenTask.addOnFailureListener { exception ->
                Timber.e(exception, "FCM Token: Failed to retrieve token")
                AnalyticsEvents.logEvent(AnalyticsEvents.user_have_notif_and_no_token + "_" + user?.id)
            }
        } else {
            AnalyticsEvents.logEvent(AnalyticsEvents.has_user_disabled_notif)
            (requireActivity() as? MainActivity)?.sendRegistrationToServer("")
        }
    }

    private fun increaseCounter() {
        val sharedPreferences = EntourageApplication.get().sharedPreferences
        var count = sharedPreferences.getInt("COUNT_DISCUSSION_ASK", 0)
        sharedPreferences.edit { putInt("COUNT_DISCUSSION_ASK", ++count) }
    }

    private fun sendUserDiscussionStatus() {
        if (!isAdded) return
        val sharedPreferences = EntourageApplication.get().sharedPreferences
        val isInterested = sharedPreferences.getBoolean("DISCUSSION_INTERESTED", false)
        val userRefused = sharedPreferences.getBoolean("USER_REFUSED_POPUP", false)
        if (userRefused) return
        userPresenter.updateUser(isInterested)
    }

    private fun sendToken() {
        FirebaseMessaging.getInstance().fcmTokenTask.addOnSuccessListener { token ->
            (activity as? MainActivity)?.sendRegistrationToServer(token)
        }
    }

    private fun deleteToken(){
        (requireActivity() as? MainActivity)?.deleteApplicationInfo {
            //TODO WHY WHY WHY
            (requireActivity() as? MainActivity)?.sendRegistrationToServer("")

        }
    }

    private fun updateUnreadCount(unreadMessages: UnreadMessages?) {
        EntourageApplication.get().mainActivity?.let {
            val viewModel = ViewModelProvider(it)[CommunicationHandlerBadgeViewModel::class.java]
            viewModel.badgeCount.postValue(unreadMessages)
        }
    }

    private fun callToInitHome() {
        if (isAdded) {
            EntourageApplication.get().me()?.id?.let { meId ->
                homePresenter.getAllEvents(
                    pageEvent,
                    nbOfItemForHozrizontalList,
                    currentFilters.travel_distance(),
                    currentFilters.latitude(),
                    currentFilters.longitude(),
                    "future"
                )
                homePresenter.getPedagogicalResources()
                homePresenter.getInitialPedagogicalResources()
                homePresenter.getNotificationsCount()
                // ATTENTION: getWelcomeResource() a été retiré d'ici pour éviter l'auto-validation !
                userPresenter.getUser(meId)
            }
        }
    }

    private fun doTotalchecksumToDisplayHomeFirstTime() {
        totalchecksum++
        // CORRECTION: On fait un fade out sur la progress bar plutôt que de changer la visibilité du RV
        // Ça évite le saut de contenu
        if (totalchecksum >= 4) {
            if (concatAdapter.adapters.contains(homeSkeletonAdapter)) {
                concatAdapter.removeAdapter(homeSkeletonAdapter)
                concatAdapter.addAdapter(welcomeJourneyAdapter)
                suggestionSection?.adapters?.forEach { concatAdapter.addAdapter(it) }
                // Avec le moteur de suggestion, la home ne garde que le parcours de bienvenue OU les
                // suggestions, puis la partie basse : plus de sections entraides, événements, groupes.
                if (suggestionSection == null) {
                    concatAdapter.addAdapter(initialPedagoHeaderAdapter)
                    concatAdapter.addAdapter(initialPedagoWrapperAdapter)
                    concatAdapter.addAdapter(actionHeaderAdapter)
                    concatAdapter.addAdapter(actionWrapperAdapter)
                    concatAdapter.addAdapter(actionButtonAdapter)
                    concatAdapter.addAdapter(eventHeaderAdapter)
                    concatAdapter.addAdapter(eventWrapperAdapter)
                    concatAdapter.addAdapter(eventButtonAdapter)
                    concatAdapter.addAdapter(homeSuggestionConnectionAdapter)
                    concatAdapter.addAdapter(homeSuggestionNextStepAdapter)
                    concatAdapter.addAdapter(groupHeaderAdapter)
                    concatAdapter.addAdapter(groupWrapperAdapter)
                    concatAdapter.addAdapter(groupButtonAdapter)
                }
                concatAdapter.addAdapter(homeToolsAdapter)
                concatAdapter.addAdapter(pedagoHeaderAdapter)
                concatAdapter.addAdapter(homePedagoAdapter)
                binding.rvHome.scheduleLayoutAnimation()
            }
            if (binding.progressBar.visibility == View.VISIBLE) {
                binding.progressBar.animate()
                    .alpha(0f)
                    .setDuration(200)
                    .withEndAction {
                        binding.progressBar.visibility = View.GONE
                    }
                    .start()
            }
            if (binding.homeHeader.alpha < 1f) {
                binding.homeHeader.animate().alpha(1f).duration = 200
            }
        }
    }

    private fun resetFilter() {
        currentFilters = EventActionLocationFilters()
        currentSectionsFilters = ActionSectionFilters()
    }

    private fun setNotifButton() {
        binding.uiLayoutNotif.setOnClickListener {
            AnalyticsEvents.logEvent(AnalyticsEvents.Action__Home__Notif)
            val intent = Intent(requireContext(), InAppNotificationsActivity::class.java)
            intent.putExtra(Const.NOTIF_COUNT, homePresenter.notifsCount.value)
            activityResultLauncher.launch(intent)
        }
    }

    private fun setObservations() {
        setupPresenterObservers()
        setupDiscussionObservers()
    }

    private fun setupPresenterObservers() {
        homePresenter.summary.observe(viewLifecycleOwner) { updateContributionsView(it) }
        homePresenter.getAllEvents.observe(viewLifecycleOwner) { handleEvent(it) }
        homePresenter.getAllActions.observe(viewLifecycleOwner) { handleAction(it) }
        homePresenter.pedagogicalContent.observe(viewLifecycleOwner) { handlePedago(it) }
        homePresenter.pedagogicalInitialContent.observe(viewLifecycleOwner) { handleInitialPedago(it) }
        homePresenter.notifsCount.observe(viewLifecycleOwner) { updateNotifsCount(it) }
        homePresenter.welcomeResource.observe(viewLifecycleOwner) { pedago ->
            welcomeVideoUrl = pedago.url
            welcomeVideoHtml = pedago.html

            currentVideoWebView?.let { webView ->
                if (!welcomeVideoUrl.isNullOrBlank()) {
                    loadCleanVideo(webView, welcomeVideoUrl!!)
                }
            }
        }
        homePresenter.suggestionData.observe(viewLifecycleOwner) { response ->
            homeSuggestionConnectionAdapter.setSuggestion(response?.connection)
            homeSuggestionNextStepAdapter.setSuggestion(response?.nextStep)
        }
        actionsPresenter.unreadMessages.observe(viewLifecycleOwner) { updateUnreadCount(it) }
    }

    private fun setupDiscussionObservers() {
        discussionsPresenter.newConversation.observe(viewLifecycleOwner) { conversation ->
            conversation?.let {
                startActivity(
                    Intent(requireContext(), DetailConversationActivity::class.java)
                        .putExtra(Const.ID, it.id)
                        .putExtra(Const.POST_ID, it.id)
                        .putExtra(Const.POST_AUTHOR_ID, it.user?.id)
                        .putExtra(Const.IS_CONVERSATION_1TO1, true)
                        .putExtra(Const.IS_MEMBER, true)
                        .putExtra(Const.IS_CONVERSATION, true)
                        .putExtra(Const.HAS_TO_SHOW_MESSAGE, it.hasToShowFirstMessage())
                )
            }
        }
    }


    fun handleGroup(allGroup: MutableList<Group>?) {
        if (allGroup == null) return
        doTotalchecksumToDisplayHomeFirstTime()

        this.homeGroupAdapter.resetData(allGroup)
        groupHeaderAdapter.update(getString(R.string.home_title_group), getString(R.string.home_subtitle_group), false)
        groupWrapperAdapter.setVisible(false)
        groupButtonAdapter.update(getString(R.string.home_btn_more_group), false)
    }

    fun handleEvent(allEvent: MutableList<Events>?) {
        if (allEvent == null) return
        doTotalchecksumToDisplayHomeFirstTime()

        this.homeEventAdapter.resetData(allEvent)

        val showEvents = allEvent.isNotEmpty()
        eventHeaderAdapter.update(getString(R.string.home_title_event), getString(R.string.home_subtitle_event), showEvents)
        eventWrapperAdapter.setVisible(showEvents)
        eventButtonAdapter.update(getString(R.string.home_btn_more_event), showEvents)
    }

    fun handleAction(allAction: MutableList<Action>?) {
        if (allAction == null) return
        doTotalchecksumToDisplayHomeFirstTime()

        isActionEmpty = allAction.isEmpty()

        this.homeActionAdapter.resetData(allAction)

        val showActions = !isActionEmpty
        var title = getString(R.string.home_title_action)
        var subtitle = getString(R.string.home_subtitle_action)
        var btnText = getString(R.string.home_btn_more_action)
        var clickListener: () -> Unit = {
            AnalyticsEvents.logEvent(AnalyticsEvents.Action_Home_Demand_All)
            (requireActivity() as? MainActivity)?.goDemand()
        }

        if (isContribution) {
            title = getString(R.string.home_title_action_contrib)
            subtitle = getString(R.string.home_subtitle_action_contrib)
            btnText = getString(R.string.home_btn_more_action_contrib)
            clickListener = {
                AnalyticsEvents.logEvent(AnalyticsEvents.Action_Home_Contrib_All)
                val mainActivity = (requireActivity() as? MainActivity)
                mainActivity?.goContrib()
            }
        }

        actionHeaderAdapter.update(title, subtitle, showActions)
        actionWrapperAdapter.setVisible(showActions) // NOUVEAU : On gère la visibilité du wrapper
        actionButtonAdapter.update(btnText, showActions, clickListener)
    }

    fun handleInitialPedago(allPedago: MutableList<Pedago>?) {
        if (allPedago == null) return
        doTotalchecksumToDisplayHomeFirstTime()

        this.homeInitialPedagoAdapter.resetData(allPedago)

        var show = allPedago.isNotEmpty()
        val me = EntourageApplication.me(activity)
        if (show && me != null) {
            val involvements = me.involvements
            val hasResourcesWish = involvements.any { it.equals("resources", ignoreCase = true) }
            if (!hasResourcesWish) {
                show = false
            }
        }

        initialPedagoHeaderAdapter.update(getString(R.string.home_title_sensibilisation), getString(R.string.home_subtitle_sensibilisation), show)
        initialPedagoWrapperAdapter.setVisible(show)
    }

    fun handlePedago(allPedago: MutableList<Pedago>?) {
        if (allPedago == null) return
        doTotalchecksumToDisplayHomeFirstTime()

        val pedagos: MutableList<Pedago> = mutableListOf()
        for (pedago in allPedago) {
            if (pedagos.size > 2) {
                break
            }
            if (pedago.watched == false) {
                pedagos.add(pedago)
            }
        }

        for (pedago in allPedago) {
            pedago.id?.let { id ->
                val createEventId: Int = BuildConfig.PEDAGO_CREATE_EVENT_ID
                val createGroupId: Int = BuildConfig.PEDAGO_CREATE_GROUP_ID
                if (id == createEventId) {
                    this.pedagoItemForCreateEvent = pedago
                }
                if (id == createGroupId) {
                    this.pedagoItemForCreateGroup = pedago
                }
            }
        }

        this.homePedagoAdapter.resetData(pedagos)
        // Le titre n'est affiché que s'il reste au moins un contenu non lu (comme sur iOS).
        pedagoHeaderAdapter.update(getString(R.string.home_title_discover_contents), null, pedagos.isNotEmpty())
        homePresenter.getSummary()
    }

    private fun updateContributionsView(summary: Summary) {
        if (!isAdded) return

        handleWelcomeJourneyState(summary)

        val isAssociationFromSummary = summary.association == true
        EntourageApplication.get().sharedPreferences.edit {
            putBoolean(PREF_IS_ASSOCIATION_FROM_SUMMARY, isAssociationFromSummary)
        }
        EnhancedOnboarding.isAssociationFromSummary = isAssociationFromSummary
        EnhancedOnboarding.preference = summary.preference ?: ""
        onActionUnclosed(summary)
        if (summary.signablePermission != null) {
            signablePermission = summary.signablePermission!!
            HomeState.signablePermission = summary.signablePermission!!
        }

        isContribution = summary.preference.equals("contribution")
        isContribProfile = isContribution

        homeActionAdapter.setContrib(isContribution)

        if (isContribution) {
            homePresenter.getAllContribs(
                0,
                nbOfItemForVerticalList,
                currentFilters.travel_distance(),
                currentFilters.latitude(),
                currentFilters.longitude(),
                currentSectionsFilters.getSectionsForWS()
            )
        } else {
            homePresenter.getAllDemands(
                0,
                nbOfItemForVerticalList,
                currentFilters.travel_distance(),
                currentFilters.latitude(),
                currentFilters.longitude(),
                currentSectionsFilters.getSectionsForWS()
            )
        }
    }

    private fun updateNotifsCount(count: Int) {
        if (count > 0) {
            if (count > 9) {
                binding.tvNumberOfFilter.text = "9+"
            } else {
                binding.tvNumberOfFilter.text = count.toString()
            }
            binding.cardNotifNumber.visibility = View.VISIBLE
        } else {
            binding.cardNotifNumber.visibility = View.INVISIBLE
        }

        context?.resources?.let { resources ->
            binding.uiBellNotif.setImageDrawable(
                ResourcesCompat.getDrawable(
                    resources,
                    R.drawable.ic_notif_off,
                    null
                )
            )
        }
    }

    private fun updateAvatar() {
        with(binding) {
            avatar.let { photoView ->
                user?.avatarURL?.let { avatarURL ->
                    Glide.with(requireActivity())
                        .load(avatarURL)
                        .placeholder(R.drawable.placeholder_user)
                        .circleCrop()
                        .into(photoView)
                } ?: run {
                    photoView.setImageResource(R.drawable.placeholder_user)
                }
            }
        }
    }

    private fun updateUser(user: User) {
        this.user = user
        updateAvatar()

    }

    private fun checkBirthday() {
        if (user?.isBirthday == true) {
            val prefs = EntourageApplication.get().sharedPreferences
            val lastShownYear = prefs.getInt(PREF_BIRTHDAY_SHOWN_YEAR, -1)
            val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)

            if (lastShownYear != currentYear) {
                prefs.edit { putInt(PREF_BIRTHDAY_SHOWN_YEAR, currentYear) }
                if (isAdded) {
                    startActivity(Intent(requireContext(), BirthdayActivity::class.java))
                }
            }
        }
    }

    private fun setProfileButton() {
        binding.avatar.setOnClickListener {
            AnalyticsEvents.logEvent(AnalyticsEvents.Action__Tab__Profil)
            activityResultLauncher.launch(Intent(context, MyProfileFullActivity::class.java))
        }
    }

    private fun setRecyclerViewScrollListener() {
        binding.rvHome.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                super.onScrolled(recyclerView, dx, dy)

                val scrollY = binding.rvHome.computeVerticalScrollOffset()
                val layoutParamsHomeHeader = binding.homeHeader.layoutParams as ViewGroup.MarginLayoutParams

                if (isAnimating) {
                    return
                }

                if (scrollY == 0) {
                    isAnimating = false
                    if (layoutParamsHomeHeader.topMargin != DEFAULT_MARGIN) {
                        layoutParamsHomeHeader.topMargin = DEFAULT_MARGIN
                        binding.homeHeader.layoutParams = layoutParamsHomeHeader
                    }
                    if (binding.homeTitle.visibility != View.VISIBLE) {
                        binding.homeTitle.visibility = View.VISIBLE
                    }
                } else if (scrollY > 50 && dy > 0 && binding.homeTitle.isVisible) {
                    isAnimating = true
                    startAnimation(layoutParamsHomeHeader, View.GONE)
                } else if (scrollY <= 50 && dy < 0 && binding.homeTitle.isGone) {
                    isAnimating = true
                    startAnimation(layoutParamsHomeHeader, View.VISIBLE)
                }
            }
        })
    }

    private fun startAnimation(
        layoutParamsHomeHeader: ViewGroup.MarginLayoutParams,
        titleVisibility: Int
    ) {
        val animator = ValueAnimator.ofInt(
            layoutParamsHomeHeader.topMargin,
            if (titleVisibility == View.GONE) NEW_MARGIN else DEFAULT_MARGIN
        ).apply {
            duration = 100
            addUpdateListener { animation ->
                val animatedValue = animation.animatedValue as Int
                if (layoutParamsHomeHeader.topMargin != animatedValue) {
                    layoutParamsHomeHeader.topMargin = animatedValue
                    binding.homeHeader.layoutParams = layoutParamsHomeHeader
                }
                if (binding.homeTitle.visibility != titleVisibility) {
                    binding.homeTitle.visibility = titleVisibility
                }
            }
            doOnEnd {
                isAnimating = false
            }
        }
        animator.start()
    }


    private fun onActionUnclosed(summary: Summary) {
        summary.unclosedAction?.let { unclosedAction ->
            if (unclosedAction.actionType == "solicitation") {
                handleSolicitationAction(unclosedAction)
            }
            if (unclosedAction.actionType == "contribution") {
                handleContributionAction(unclosedAction)
            }
        }
    }

    private fun handleSolicitationAction(unclosedAction: SummaryAction) {
        AnalyticsEvents.logEvent(AnalyticsEvents.View__StateDemandPop__Day10)
        unclosedAction.title?.let { contentText ->
            CustomAlertDialog.showForLastActionOneDemand(
                requireContext(),
                getString(R.string.custom_dialog_action_title_one_demand),
                contentText,
                getString(R.string.custom_dialog_action_content_one_demande),
                getString(R.string.yes),
                onNo = {
                    AnalyticsEvents.logEvent(AnalyticsEvents.Clic__StateDemandPop__No__Day10)
                    AnalyticsEvents.logEvent(AnalyticsEvents.View__StateDemandPop__No__Day10)
                    CustomAlertDialog.showForLastActionTwo(
                        requireContext(),
                        getString(R.string.custom_dialog_action_title_two),
                        getString(R.string.custom_dialog_action_content_two_demande),
                        getString(R.string.custom_dialog_action_two_button_contrib),
                        onYes = {
                            (requireActivity() as? MainActivity)?.goDemand()
                            AnalyticsEvents.logEvent(AnalyticsEvents.Clic__SeeDemand__Day10)
                        }
                    )
                },
                onYes = {
                    AnalyticsEvents.logEvent(AnalyticsEvents.Clic__StateDemandPop__Yes__Day10)
                    AnalyticsEvents.logEvent(AnalyticsEvents.View__DeleteDemandPop__Day10)
                    unclosedAction.id?.let { id ->
                        actionsPresenter.cancelAction(id, true, true, "")
                        CustomAlertDialog.showForLastActionThree(
                            requireContext(),
                            getString(R.string.custom_dialog_action_title_three),
                            getString(R.string.custom_dialog_action_content_three_demande)
                        )
                    }
                }
            )
        }
    }

    private fun handleContributionAction(unclosedAction: SummaryAction) {
        AnalyticsEvents.logEvent(AnalyticsEvents.View__StateContribPop__Day10)
        unclosedAction.title?.let { contentText ->
            CustomAlertDialog.showForLastActionOneContrib(
                requireContext(),
                getString(R.string.custom_dialog_action_title_one_contrib),
                contentText,
                getString(R.string.custom_dialog_action_content_one_contrib),
                getString(R.string.yes),
                onNo = {
                    AnalyticsEvents.logEvent(AnalyticsEvents.Clic__StateContribPop__No__Day10)
                    AnalyticsEvents.logEvent(AnalyticsEvents.View__StateContribPop__No__Day10)
                    CustomAlertDialog.showForLastActionTwo(
                        requireContext(),
                        getString(R.string.custom_dialog_action_title_two),
                        getString(R.string.custom_dialog_action_content_two_contrib),
                        getString(R.string.custom_dialog_action_two_button_demand),
                        onYes = {
                            (requireActivity() as? MainActivity)?.goDemand()
                            AnalyticsEvents.logEvent(AnalyticsEvents.Clic__SeeContrib__Day10)
                        }
                    )
                },
                onYes = {
                    AnalyticsEvents.logEvent(AnalyticsEvents.Clic__StateContribPop__Yes__Day10)
                    AnalyticsEvents.logEvent(AnalyticsEvents.View__DeleteContribPop__Day10)
                    unclosedAction.id?.let { id ->
                        actionsPresenter.cancelAction(id, false, true, "")
                        CustomAlertDialog.showForLastActionThree(
                            requireContext(),
                            getString(R.string.custom_dialog_action_title_three),
                            getString(R.string.custom_dialog_action_content_three_contrib)
                        )
                    }
                }
            )
        }
    }


    override fun onHomeChangeLocationUpdateClearFragment() {
        binding.frameLayoutChangeLocation.visibility = View.GONE
        callToInitHome()
    }

    private fun loadCleanVideo(webView: android.webkit.WebView, videoUrl: String) {
        val cleanUrl = if (videoUrl.contains("?")) "$videoUrl&rel=0" else "$videoUrl?rel=0"
        val customHtml = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
                <style>
                    body, html { margin: 0; padding: 0; width: 100%; height: 100%; background-color: #000000; overflow: hidden; }
                    iframe { width: 100%; height: 100%; border: none; }
                </style>
            </head>
            <body>
                <iframe src="$cleanUrl" frameborder="0" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>
            </body>
            </html>
        """.trimIndent()

        webView.loadDataWithBaseURL("https://www.entourage.social", customHtml, "text/html", "utf-8", null)
    }

    companion object {
        var isContribProfile = false
        var signablePermission = false
        private const val PREF_GATING_ZONE_SHOWN = "PREF_GATING_ZONE_SHOWN"
        private const val PREF_GATING_NOTIF_SHOWN = "PREF_GATING_NOTIF_SHOWN"
        internal const val PREF_GATING_ENHANCED_ONBOARDING_SHOWN =
            "PREF_GATING_ENHANCED_ONBOARDING_SHOWN"

        const val PREF_ENHANCED_ONBOARDING_COMPLETED = "PREF_ENHANCED_ONBOARDING_COMPLETED"
        private const val PREF_IS_ASSOCIATION_FROM_SUMMARY = "PREF_IS_ASSOCIATION_FROM_SUMMARY"
        private const val PREF_BIRTHDAY_SHOWN_YEAR = "PREF_BIRTHDAY_SHOWN_YEAR"

        // Variable pour mémoriser si le parcours était fini au lancement
        private var hasInitiallyCompletedAll: Boolean? = null
        // On stocke l'ID pour réinitialiser l'état si on change de compte
        private var currentUserIdForJourney: Int? = null
        // Le parcours a été affiché pendant cette session (félicitations quand le back le retire car terminé)
        private var journeyShownThisSession = false
        // Le back a été informé du masquage manuel pour cet utilisateur (sinon on le lui redit une fois)
        private var hideSyncedForUserId: Int? = null

        private const val MENU_HIDE_JOURNEY = 1

        private fun welcomeJourneyLastConnectionKey(userId: Int) = "PREF_WELCOME_JOURNEY_LAST_CONNECTION_$userId"

        private fun welcomeJourneyHiddenKey(userId: Int) = "PREF_WELCOME_JOURNEY_HIDDEN_$userId"

        /**
         * Debug / tests e2e uniquement (ignoré hors BuildConfig.DEBUG) : remplace `summary.events`
         * par de fausses données pour piloter l'état du parcours de bienvenue.
         */
        var summaryEventsOverride: List<String>? = null
    }
}

