package social.entourage.android

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.NavigationUI
import androidx.navigation.ui.setupWithNavController
import com.google.android.material.badge.BadgeDrawable
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import social.entourage.android.actions.create.CreateActionActivity
import social.entourage.android.api.MetaDataRepository
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.ReactionType
import social.entourage.android.api.model.formatEventStartTime
import social.entourage.android.api.model.notification.PushNotificationMessage
import social.entourage.android.api.request.userConfig
import social.entourage.android.base.BaseSecuredActivity
import social.entourage.android.databinding.ActivityMainBinding
import social.entourage.android.deeplinks.UniversalLinkManager
import social.entourage.android.enhanced_onboarding.OnboardingNavigation
import social.entourage.android.events.EventsPresenter
import social.entourage.android.guide.GDSMainActivity
import social.entourage.android.home.BirthdayActivity
import social.entourage.android.home.CommunicationHandlerBadgeViewModel
import social.entourage.android.home.EventConfirmationDialogFragment
import social.entourage.android.home.HomeFragment
import social.entourage.android.home.UnreadMessages
import social.entourage.android.language.LanguageManager
import social.entourage.android.main_filter.MainFilterActivity
import social.entourage.android.notifications.NotificationActionManager
import social.entourage.android.notifications.PushNotificationManager
import social.entourage.android.profile.MyProfileFullActivity
import social.entourage.android.tools.log.AnalyticsEvents
import social.entourage.android.tools.updatePaddingBottomForEdgeToEdge
import social.entourage.android.tools.utils.Const
import social.entourage.android.tools.utils.fcmTokenTask
import social.entourage.android.tools.utils.overrideTransitionCompat
import social.entourage.android.tools.utils.parcelableExtra
import social.entourage.android.tools.view.WebViewFragment
import social.entourage.android.user.UserPresenter
import timber.log.Timber
import social.entourage.android.api.json.AppJson

class MainActivity : BaseSecuredActivity() {
    private lateinit var navController: NavController
    private val presenter: MainPresenter = MainPresenter(this)
    private val userPresenter: UserPresenter by lazy { UserPresenter() }
    private lateinit var eventPresenter: EventsPresenter
    private val profileLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    private lateinit var viewModel: CommunicationHandlerBadgeViewModel
    private val universalLinkManager = UniversalLinkManager(this)
    private var fromDeepLinkGoDiscoverGroup = false
    private var fromDeepLinkGoWelcomeVideo = false
    private lateinit var updateActivityResultLauncher: ActivityResultLauncher<IntentSenderRequest>

    override fun onCreate(savedInstanceState: Bundle?) {
        // Home XML ou Compose (branche homeCompose) : à poser avant la restauration des fragments.
        supportFragmentManager.fragmentFactory = social.entourage.android.home.HomeFragmentFactory()
        super.onCreate(savedInstanceState)
        updateMainLanguage()
        enableEdgeToEdge()

        instance = this
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        viewModel = ViewModelProvider(this)[CommunicationHandlerBadgeViewModel::class.java]
        eventPresenter = ViewModelProvider(this).get(EventsPresenter::class.java)
        viewModel.badgeCount.observe(this, ::handleUpdateBadgeResponse)
        userPresenter.isGetUserSuccess.observe(this, ::handleResponse)
        userPresenter.user.observe(this, handleUserResponse)
        eventPresenter.getEvent.observe(this, ::handleEventResponse)
        initializeNavBar()
        if (authenticationController.isAuthenticated) {
            //refresh the user info from the server
            presenter.updateUser()
        }
        handleUniversalLinkFromMain(this.intent)
        updateActivityResultLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK) {
                AnalyticsEvents.logEvent(AnalyticsEvents.clic_update_version_cancel)
                Timber.tag("Update")
                    .e("La mise à jour a échoué ou a été annulée par l'utilisateur.")
            } else {
                AnalyticsEvents.logEvent(AnalyticsEvents.clic_update_version_validate)
            }
        }
        checkForAppUpdate()
        //ifEventLastDay(591022)
        updatePaddingBottomForEdgeToEdge(binding.navView)
    }

    fun hideBottomBar() {
        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
        bottomNavigationView.visibility = View.GONE
    }

    fun showBottomBar() {
        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
        bottomNavigationView.visibility = View.VISIBLE
    }

    fun setGoDiscoverGroupFromDeepL(bool: Boolean) {
        this.fromDeepLinkGoDiscoverGroup = bool
    }

    fun getFromDeepLGoDiscoverGroup(): Boolean {
        return this.fromDeepLinkGoDiscoverGroup
    }

    fun setGoWelcomeVideoFromDeepL(bool: Boolean) {
        this.fromDeepLinkGoWelcomeVideo = bool
    }

    fun getFromDeepLGoWelcomeVideo(): Boolean {
        return this.fromDeepLinkGoWelcomeVideo
    }

    override fun onStart() {
        presenter.checkForUpdate(this)
        super.onStart()
    }

    fun handleUniversalLinkFromMain(intent: Intent) {
        intent.data?.let { uri ->
            universalLinkManager.handleUniversalLink(uri)
            intent.data = null
        }
    }

    fun displayAppUpdateDialog() {
        val builder = AlertDialog.Builder(this)
        val dialog = builder.setView(R.layout.layout_dialog_version_update)
            .setCancelable(false)
            .create()
        dialog.show()
        val updateButton = dialog.findViewById<Button>(R.id.update_dialog_button)
        updateButton?.setOnClickListener {
            try {
                val uri = Uri.parse(getString(R.string.market_url, packageName))
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (e: Exception) {
                Toast.makeText(
                    this,
                    R.string.error_google_play_store_not_installed,
                    Toast.LENGTH_SHORT
                ).show()
                dialog.cancel()
            }
        }
    }

    private fun handleUpdateBadgeResponse(unreadMessages: UnreadMessages?) {
        if (unreadMessages == null) return
        addBadge(unreadMessages.unreadConversationsCount ?: 0)
        addGroupBadge(unreadMessages.unreadNeighborhoodsCount ?: 0)
    }

    override fun onResume() {
        updateMainLanguage()
        super.onResume()
        initializeMetaData()
        if (authenticationController.isAuthenticated) {
            //initialize the push notifications
            updateAnalyticsInfo()
        }

        if (this.intent != null) {
            useIntentForRedirection(this.intent)
        }
        if (shouldLaunchEventPopUp != 0) {
            ifEventLastDay(shouldLaunchEventPopUp)
            shouldLaunchEventPopUp = 0
        }

    }

    private fun checkForAppUpdate() {
        val appUpdateManager = AppUpdateManagerFactory.create(this)
        val appUpdateInfoTask = appUpdateManager.appUpdateInfo

        appUpdateInfoTask.addOnSuccessListener { appUpdateInfo ->
            // Le callback est asynchrone : l'activité peut avoir été détruite entre-temps,
            // auquel cas le launcher est désenregistré et launch() lèverait une IllegalStateException.
            if (isFinishing || isDestroyed) return@addOnSuccessListener
            if (appUpdateInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                && appUpdateInfo.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
            ) {
                try {
                    AnalyticsEvents.logEvent(AnalyticsEvents.view_update_version)
                    appUpdateManager.startUpdateFlowForResult(
                        appUpdateInfo,
                        updateActivityResultLauncher,
                        AppUpdateOptions.defaultOptions(AppUpdateType.IMMEDIATE)
                    )
                } catch (e: IntentSender.SendIntentException) {
                    e.printStackTrace()
                } catch (e: IllegalStateException) {
                    Timber.tag("Update").e(e, "Launcher de mise à jour non enregistré")
                }
            }
        }
    }



    fun updateMainLanguage() {
        updateLanguage()
        val id = EntourageApplication.me(this)?.id
        if (id != null) {
            userPresenter.getUser(id)
        }
        if (id != null) {
            userPresenter.updateLanguage(id, LanguageManager.loadLanguageFromPreferences(this))
            LanguageManager.setLocale(this, LanguageManager.loadLanguageFromPreferences(this))
        }
        val sharedPrefs = EntourageApplication.get().sharedPreferences
        if (!sharedPrefs.contains("translatedByDefault")) {
            val editor = sharedPrefs.edit()
            editor.putBoolean("translatedByDefault", true)
            editor.apply()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    fun handleResponse(success: Boolean) {

    }

    private val handleUserResponse: (social.entourage.android.api.model.User?) -> Unit = { user ->
        user?.let {
            EntourageApplication.get().saveUser(user)
        }
    }

    private fun handleOnboardingNavigation(navigation: OnboardingNavigation) {
        when (navigation) {
            is OnboardingNavigation.WelcomeGroup -> {
                goGroup()
            }
            is OnboardingNavigation.Events -> {
                // « Voir tous les événements » : la liste complète, sans le filtre des intérêts d'onboarding
                // (shouldLaunchEvent à false : goEvent() réinitialise les filtres et la bulle « filtres appliqués » n'apparaît pas).
                shouldLaunchEvent = false
                goEvent()
            }
            is OnboardingNavigation.Donations -> {
                goContrib()
            }
            is OnboardingNavigation.CreateActionDemand -> {
                val intent = Intent(this, CreateActionActivity::class.java)
                intent.putExtra(Const.IS_ACTION_DEMAND, true)
                startActivity(intent)
                overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
            }
            is OnboardingNavigation.CreateActionContribution -> {
                val intent = Intent(this, CreateActionActivity::class.java)
                intent.putExtra(Const.IS_ACTION_DEMAND, false)
                startActivity(intent)
                overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
            }
            is OnboardingNavigation.Quiz -> {
                val urlString = "https://kahoot.it/challenge/45371e80-fe50-4be5-afec-b37e3d50ede2_1733228323615"
                WebViewFragment.newInstance(urlString, 0, true)
                    .show(supportFragmentManager, WebViewFragment.TAG)
            }
            is OnboardingNavigation.Profile -> {
                showProfile()
            }
            is OnboardingNavigation.Home -> {
                // Stay on home
            }
        }
    }

    fun useIntentForRedirection(intent: Intent) {
    
        val onboardingNav = intent.parcelableExtra<OnboardingNavigation>("extra_onboarding_navigation")
        if (onboardingNav != null) {
            intent.removeExtra("extra_onboarding_navigation")
            handleOnboardingNavigation(onboardingNav)
            return
        }

        // Seul un intent de push est consommé : celui du lanceur (ACTION_MAIN) garde son action, sinon
        // ActivityScenario ne reconnaît plus l'activité qu'il a lancée et les tests e2e attendent RESUMED
        // jusqu'au timeout. checkIntentAction() n'agit de toute façon que sur une push (KEY_CONTENT).
        intent.action?.takeIf { intent.hasExtra(PushNotificationManager.KEY_CONTENT) }?.let { action ->
            // La push doit être consommée une seule fois : onResume() rappelle cette méthode avec le même
            // intent à chaque retour sur MainActivity (ex. back depuis le groupe ouvert), ce qui rouvrait
            // l'écran en boucle.
            val extras = intent.extras
            intent.removeExtra(PushNotificationManager.KEY_CONTENT)
            intent.action = null
            checkIntentAction(action, extras)
        }


        val isFromWidget = intent.getBooleanExtra("isFromWidget", false)
        if (isFromWidget) {
            intent.removeExtra("isFromWidget")
            goEvent()
            return
        }
        val goContrib = intent.getBooleanExtra("goContrib", false)
        val goDemand = intent.getBooleanExtra("goDemand", false)
        val goDiscoverGroup = intent.getBooleanExtra("goDiscoverGroup", false)
        val goDiscoverEvent = intent.getBooleanExtra("goDiscoverEvent", false)
        val badgeKey = intent.getStringExtra("badgeKey")
        if (badgeKey != null) {
            intent.removeExtra("badgeKey")
            goHome()
            // Called from onNewIntent() before onResume(): wait until resumed to avoid state-loss crash
            lifecycleScope.launch {
                withResumed {
                    social.entourage.android.badges.BadgeUnlockedBottomSheet.newInstance(badgeKey)
                        .show(supportFragmentManager, "BadgeUnlocked")
                }
            }
            return
        }

        val goBirthday = intent.getBooleanExtra("goBirthday", false)
        val goWelcomeVideo = intent.getBooleanExtra("goWelcomeVideo", false)


        if (goBirthday) {
            intent.removeExtra("goBirthday")
            goHome()
            startActivity(Intent(this, BirthdayActivity::class.java))
            return
        }

        if (goWelcomeVideo) {
            intent.removeExtra("goWelcomeVideo")
            this.setGoWelcomeVideoFromDeepL(true)
            goHome()
            return
        }

        if (goContrib) {
            intent.removeExtra("goContrib")
            goContrib()
            return
        }
        else if(goDiscoverGroup){
            intent.removeExtra("goDiscoverGroup")
            this.setGoDiscoverGroupFromDeepL(goDiscoverGroup)
            goGroup()
            return
        }
        else if(goDiscoverEvent){
            intent.removeExtra("goDiscoverEvent")
            goEvent()
            return
        }
        else if(goDemand){
            goDemand()
            return
        }

        val badgeNavTab = intent.getStringExtra(EXTRA_BADGE_NAV_TAB)
        if (badgeNavTab != null) {
            intent.removeExtra(EXTRA_BADGE_NAV_TAB)
            when (badgeNavTab) {
                "messages" -> goConv()
                "groups" -> goGroup()
                "events" -> goEvent()
                else -> goHome()
            }
            return
        }

        else {
            this.intent = intent
            handleUniversalLinkFromMain(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        this.intent = intent
        useIntentForRedirection(intent)
    }

    private fun updateAnalyticsInfo() {
        authenticationController.me?.let { user ->
            AnalyticsEvents.updateUserInfo(
                user,
                applicationContext,
                NotificationManagerCompat.from(this).areNotificationsEnabled()
            )
        }
    }

    private fun checkIntentAction(action: String, extras: Bundle?) {
        extras?.getString(PushNotificationManager.KEY_CONTENT)?.let { rawContent ->
            val pushContent = AppJson.decode<social.entourage.android.api.model.notification.PushNotificationContent>(rawContent)

            pushContent?.extra?.let { extra ->
                // 1. GESTION SPÉCIALE ANNIVERSAIRE (ou tout autre "stage" sans instance)
                if (extra.stage == "birthday") {
                    NotificationActionManager.presentWelcomeAction(this, extra.stage)
                    return
                }

                // 2. GESTION BADGE
                if (!extra.badge.isNullOrEmpty()) {
                    social.entourage.android.badges.BadgeUnlockedBottomSheet.newInstance(extra.badge)
                        .show(supportFragmentManager, "BadgeUnlocked")
                    return
                }

                // 3. GESTION CLASSIQUE (avec instance)
                extra.instance?.let { instance ->
                    // Le back depuis l'écran ouvert doit revenir sur l'onglet du bon contexte
                    if (extra.popup != "outing_on_day_before") {
                        when (NotificationActionManager.getInstanceTypeFromName(instance)) {
                            NotificationActionManager.InstanceType.NEIGHBORHOODS,
                            NotificationActionManager.InstanceType.NEIGHBORHOODS_POSTS -> goGroup()
                            NotificationActionManager.InstanceType.OUTINGS,
                            NotificationActionManager.InstanceType.OUTING_POSTS -> goEvent()
                            NotificationActionManager.InstanceType.CONVERSATIONS,
                            NotificationActionManager.InstanceType.OUTINGS_MESSAGE,
                            NotificationActionManager.InstanceType.SMALLTALK -> goConv()
                            NotificationActionManager.InstanceType.CONTRIBUTIONS -> goContrib()
                            NotificationActionManager.InstanceType.SOLICITATIONS -> goDemand()
                            else -> {}
                        }
                    }
                    NotificationActionManager.presentAction(
                        this,
                        supportFragmentManager,
                        instance,
                        extra.instanceId ?: 0,
                        extra.postId,
                        stage = extra.stage,
                        popup = extra.popup,
                        tracking = extra.tracking,
                        chatMessageId = extra.chatMessageId
                    )
                }
            }
        } ?: Timber.d("wtf notif :extras null")
        intent = null
    }

    fun ifEventLastDay(eventId: Int) {
        eventPresenter.getEvent(eventId.toString())
    }

    private fun handleEventResponse(event: Events?) {
        event?.let {
            AnalyticsEvents.logEvent(AnalyticsEvents.popup_event_last_day_view)

            val context =
                this // Assure-toi que `this` est un Context, sinon utilise `getApplicationContext()` ou un autre contexte valide.
            val titleEvent = it.title?.take(30) ?: "Titre par défaut"
            val placeName = it.metadata?.displayAddress ?: "Lieu par défaut"
            val startTime = it.formatEventStartTime() + "h"

            val title = context.getString(
                R.string.popup_event_confirm_title,
                titleEvent,
                placeName,
                startTime
            )
            val description = context.getString(R.string.popup_event_confirm_content)

            val eventConfirmationDialogFragment =
                EventConfirmationDialogFragment.newInstance(title, description).apply {
                    listener = object : EventConfirmationDialogFragment.EventConfirmationListener {
                        override fun onConfirmParticipation() {
                            AnalyticsEvents.logEvent(AnalyticsEvents.popup_event_last_day_accept)
                            eventPresenter.confirmParticipation(it.id ?: 0)
                            Toast.makeText(
                                context,
                                "Merci d’avoir répondu, à bientôt !",
                                Toast.LENGTH_LONG
                            ).show()
                        }

                        override fun onDeclineParticipation() {
                            AnalyticsEvents.logEvent(AnalyticsEvents.popup_event_last_day_decline)
                            eventPresenter.leaveEvent(it.id ?: 0)
                            Toast.makeText(
                                context,
                                "Merci d’avoir répondu, à bientôt !",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }

            // Affichage du fragment
            eventConfirmationDialogFragment.show(
                (context as AppCompatActivity).supportFragmentManager,
                "eventconfirmtag"
            )
        }
    }


    private val requestNotificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            storePushNotificationPermision()
        }

    private fun initializePushNotifications() {
        val sharedPref = EntourageApplication.get().sharedPreferences
        if (!sharedPref.contains(EntourageApplication.KEY_NOTIFICATIONS_ENABLED)) {
            //while processing we assume Permission is not granted
            sharedPref.edit()
                .putBoolean(EntourageApplication.KEY_NOTIFICATIONS_ENABLED, false)
                .apply()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                //TODO
            }
        } else {
            storePushNotificationPermision()
        }
    }

    private fun storePushNotificationPermision() {
        val sharedPref = EntourageApplication.get().sharedPreferences
        var notificationsEnabled = sharedPref.getBoolean(
            EntourageApplication.KEY_NOTIFICATIONS_ENABLED,
            true
        )
        val areNotificationEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled()
        if (notificationsEnabled != areNotificationEnabled) {
            notificationsEnabled = areNotificationEnabled
            sharedPref.edit()
                .putBoolean(EntourageApplication.KEY_NOTIFICATIONS_ENABLED, areNotificationEnabled)
                .apply()
        }
        if (notificationsEnabled) {
            FirebaseMessaging.getInstance().fcmTokenTask.addOnSuccessListener { token ->
                sendRegistrationToServer(token)
            }
        }
    }

    fun sendRegistrationToServer(token: String) {
        presenter.updateApplicationInfo(token)
    }

    // ----------------------------------
    // PUSH NOTIFICATION HANDLING
    // ----------------------------------
    fun displayMessageOnCurrentEntourageInfoFragment(pushNotificationMessage: PushNotificationMessage): Boolean {
        /*val fragment =
            supportFragmentManager.findFragmentByTag(FeedItemInformationFragment.TAG) as FeedItemInformationFragment?
        return fragment != null && fragment.onPushNotificationChatMessageReceived(pushNotificationMessage)*/
        //TODO handle notif directly if right fragment
        return false
    }

    private fun initializeMetaData() {
        if (MetaDataRepository.metaData.value == null) MetaDataRepository.getMetaData()

        if (MetaDataRepository.groupImages.value == null) MetaDataRepository.getGroupImages()
        if (MetaDataRepository.eventsImages.value == null) MetaDataRepository.getEventsImages()
    }

    fun DisplayErrorFromAppLinks(errorNumber: Int) {
        //0 : EVENT
        //1 : GROUP
        //2 : ACTION
        //3 : DISCUSSION
        if (errorNumber == 0) {
            Toast.makeText(this, getString(R.string.error_get_event), Toast.LENGTH_LONG).show()
        }
        if (errorNumber == 1) {
            Toast.makeText(this, getString(R.string.error_get_group), Toast.LENGTH_LONG).show()

        }
        if (errorNumber == 2) {
            Toast.makeText(this, getString(R.string.error_get_action), Toast.LENGTH_LONG).show()

        }
        if (errorNumber == 3) {
            Toast.makeText(this, getString(R.string.error_get_discussion), Toast.LENGTH_LONG)
                .show()

        }
    }

    private fun singleTopNavOptions() = NavOptions.Builder()
        .setLaunchSingleTop(true)
        .setRestoreState(true)
        .setPopUpTo(navController.graph.startDestinationId, inclusive = false, saveState = true)
        .build()

    fun goHome() {
        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
        bottomNavigationView.selectedItemId = R.id.navigation_home
    }

    fun goGroup() {
        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
        bottomNavigationView.selectedItemId = R.id.navigation_groups
    }

    fun goEvent() {
        if (shouldLaunchEvent == false) {
            MainFilterActivity.resetAllFilters(this)
        }
        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
        bottomNavigationView.selectedItemId = R.id.navigation_events
    }

    fun goConv(isSmallTalkFilter: Boolean = false) {
        if (isSmallTalkFilter) {
            val bundle = Bundle().apply { putBoolean("isSmallTalkFilter", true) }
            navController.navigate(R.id.navigation_messages, bundle, singleTopNavOptions())
        } else {
            val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
            bottomNavigationView.selectedItemId = R.id.navigation_messages
        }
    }

    fun navigateToGroupsTab() {
        goGroup()
    }

    fun goContrib() {
        val bundle = Bundle().apply { putBoolean("isActionDemand", false) }
        navController.navigate(R.id.navigation_donations, bundle, singleTopNavOptions())
    }

    fun goDemand() {
        val bundle = Bundle().apply { putBoolean("isActionDemand", true) }
        navController.navigate(R.id.navigation_donations, bundle, singleTopNavOptions())
    }

    fun goWelcomeVideo() {
        val primary = (supportFragmentManager.findFragmentById(R.id.nav_host_fragment_activity_main) as? NavHostFragment)
            ?.childFragmentManager?.primaryNavigationFragment
        val homeFragment = primary as? HomeFragment
        val homeComposeFragment = primary as? social.entourage.android.home.HomeComposeFragment
        if (homeFragment?.isResumed == true) {
            // Home déjà affiché : onResume() ne sera pas rappelé, on ouvre la modale directement
            homeFragment.showVideoModal()
        } else if (homeComposeFragment?.isResumed == true) {
            homeComposeFragment.showVideoModal()
        } else {
            // Consommé par HomeFragment.onResume()
            setGoWelcomeVideoFromDeepL(true)
            goHome()
        }
    }

    private fun initializeNavBar() {
        val navHostFragment = supportFragmentManager.findFragmentById(
            R.id.nav_host_fragment_activity_main
        ) as NavHostFragment
        navController = navHostFragment.navController

        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
        bottomNavigationView.itemIconTintList = null

        // Laisse NavigationUI synchroniser le menu avec le NavController
        bottomNavigationView.setupWithNavController(navController)

        // Si tu veux logguer les clics, fais-le SANS naviguer toi-même :
        bottomNavigationView.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.navigation_home -> AnalyticsEvents.logEvent(AnalyticsEvents.Action_Tabbar_home)
                R.id.navigation_donations -> AnalyticsEvents.logEvent(AnalyticsEvents.Action_Tabbar_help)
                R.id.navigation_messages -> AnalyticsEvents.logEvent(AnalyticsEvents.Action_Tabbar_messages)
                R.id.navigation_groups -> {
                    AnalyticsEvents.logEvent(AnalyticsEvents.Action_Tabbar_groups)
                    MainFilterActivity.resetAllFilters(this)
                }

                R.id.navigation_events -> {
                    AnalyticsEvents.logEvent(AnalyticsEvents.Action_Tabbar_events)
                    MainFilterActivity.resetAllFilters(this)
                }
            }
            // LA navigation est faite ici par NavigationUI
            NavigationUI.onNavDestinationSelected(item, navController)
        }
    }


    private fun addBadge(count: Int) {

        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
        val badge: BadgeDrawable = bottomNavigationView.getOrCreateBadge(
            R.id.navigation_messages
        )
        badge.number = count
        badge.isVisible = true
        badge.maxCharacterCount = 2
        badge.verticalOffsetWithText = 10
        badge.backgroundColor = ContextCompat.getColor(this, R.color.tomato)
        badge.badgeTextColor = ContextCompat.getColor(this, R.color.white)
        if (count == 0) {
            bottomNavigationView.removeBadge(R.id.navigation_messages)
        }
    }

    private fun addGroupBadge(count: Int) {
        val bottomNavigationView = findViewById<BottomNavigationView>(R.id.nav_view)
        val badge: BadgeDrawable = bottomNavigationView.getOrCreateBadge(
            R.id.navigation_groups
        )
        badge.number = count
        badge.isVisible = true
        badge.maxCharacterCount = 2
        badge.verticalOffsetWithText = 10
        badge.backgroundColor = ContextCompat.getColor(this, R.color.tomato)
        badge.badgeTextColor = ContextCompat.getColor(this, R.color.white)
        if (count == 0) {
            bottomNavigationView.removeBadge(R.id.navigation_groups)
        }
    }

    fun showProfile() {
        AnalyticsEvents.logEvent(AnalyticsEvents.ACTION_PROFILE_MODPROFIL)
        profileLauncher.launch(Intent(this, MyProfileFullActivity::class.java))
    }

    fun showFeed() {
        //TODO bottomBar?.showFeed()
    }

    fun showGuide() {
        goHome()
    }

    fun showEvents() {
        goEvent()
    }

    fun showActionsTab() {
        goContrib()
    }

    fun showTutorial(forced: Boolean) {
        presenter.displayTutorial(forced)
    }

    fun showGuideMap() {
        val intent = Intent(this, GDSMainActivity::class.java)
        startActivity(intent)
        overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    fun deleteApplicationInfo(listener: () -> Unit) {
        presenter.deleteApplicationInfo(listener)
    }

    companion object {
        var instance: MainActivity? = null
        const val EXTRA_BADGE_NAV_TAB = "badge_nav_tab"
        var reactionsList: MutableList<ReactionType>? = null
        var interest: MutableList<userConfig>? = null
        var concerns: MutableList<userConfig>? = null
        var involvements: MutableList<userConfig>? = null
        var orientations: MutableList<userConfig>? = null
        var shouldLaunchEventPopUp: Int = 0
        var shouldLaunchOnboarding: Boolean = false
        var isFromProfile: Boolean = false
        var shouldLaunchEvent: Boolean = false
    }
}