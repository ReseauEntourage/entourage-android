package social.entourage.android

import android.app.Activity
import social.entourage.android.accessibility.AccessibilitySettings
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.edit
import com.google.firebase.analytics.FirebaseAnalytics
import social.entourage.android.api.ApiModule
import social.entourage.android.api.model.TimestampedObject
import social.entourage.android.api.model.User
import social.entourage.android.api.model.notification.PushNotificationContent
import social.entourage.android.api.model.notification.PushNotificationMessage
import social.entourage.android.authentication.AuthenticationController
import social.entourage.android.authentication.ComplexPreferences
import social.entourage.android.base.BaseActivity
import social.entourage.android.notifications.PushNotificationManager
import social.entourage.android.onboarding.login.LoginActivity
import social.entourage.android.onboarding.pre_onboarding.PreOnboardingStartActivity
import social.entourage.android.profile.settings.SettingsPresenter
import social.entourage.android.tools.LibrariesSupport
import social.entourage.android.tools.SafeTouchWindowCallback
import social.entourage.android.tools.log.AnalyticsEvents
import timber.log.Timber

/**
 * Application setup for Analytics, Timber and API modules
 */
class EntourageApplication : Application() {
    private val activities: ArrayList<BaseActivity> = ArrayList()
    private val highContrastAppliedTo = java.util.WeakHashMap<Activity, Boolean>()
    //lateinit var sharedPreferences: SharedPreferences
    private lateinit var librariesSupport: LibrariesSupport
    lateinit var authenticationController: AuthenticationController
    lateinit var complexPreferences: ComplexPreferences
    lateinit var apiModule: ApiModule
    private val settingsPresenter = SettingsPresenter()

    // ----------------------------------
    // LIFECYCLE
    // ----------------------------------
    override fun onCreate() {
        super.onCreate()
        // Thème de l'app sur le contexte d'application : les attributs ?attr/a11y... y ont leur valeur par défaut
        setTheme(R.style.AppTheme)
        activities.clear()
        instance = this
        complexPreferences = ComplexPreferences(this, "userPref", Context.MODE_PRIVATE)
        authenticationController = AuthenticationController()
        apiModule = ApiModule()
        librariesSupport = LibrariesSupport()
        librariesSupport.setupLibraries(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                activity.window.callback = SafeTouchWindowCallback(activity.window.callback)
                // Mode "contraste amélioré" : thème superposé appliqué avant l'inflation des vues
                AccessibilitySettings.applyTo(activity)
                highContrastAppliedTo[activity] = AccessibilitySettings.highContrast
            }
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) {
                AccessibilitySettings.refresh(activity)
                // Une activité restée en arrière-plan pendant un changement de mode se recrée au retour
                val applied = highContrastAppliedTo[activity]
                if (applied != null && applied != AccessibilitySettings.highContrast) {
                    activity.recreate()
                }
            }
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    val sharedPreferences: SharedPreferences
        get() = getSharedPreferences(PREF_KEY_ENTOURAGE, MODE_PRIVATE)


    val firebase: FirebaseAnalytics
        get() = librariesSupport.firebaseAnalytics

    fun me(): User? {
        return authenticationController.me
    }
    fun saveUser (user: User) {
        authenticationController.saveUser(user)
    }



    fun onActivityCreated(activity: BaseActivity) {
        activities.add(activity)
    }

    fun onActivityDestroyed(activity: BaseActivity) {
        activities.remove(activity)
    }

    private val loginActivity: LoginActivity?
        get() {
            activities.filterIsInstance<LoginActivity>().any {
                return it
            }
            return null
        }

    val mainActivity: MainActivity?
        get() {
            activities.filterIsInstance<MainActivity>().any() {
                return it
            }
            return null
        }

    fun finishLoginActivity() {
        Timber.d("Finishing login activity")
        loginActivity?.finish()
    }

     fun deleteAccount() {
        settingsPresenter.deleteAccount()

    }

    fun logOut() {
        authenticationController.me?.let { me ->
            //best-effort server-side push token cleanup; must not gate the actual logout/redirect
            mainActivity?.deleteApplicationInfo {}

            authenticationController.logOutUser()
            sharedPreferences.edit {
                (sharedPreferences.getStringSet(
                    KEY_TUTORIAL_DONE,
                    HashSet()
                ) as HashSet<String?>?)?.let {
                    val loggedNumbers = HashSet(it)
                    loggedNumbers.remove(me.phone)
                    putStringSet(KEY_TUTORIAL_DONE, loggedNumbers)
                }
                remove(KEY_REGISTRATION_ID)
                remove(KEY_NOTIFICATIONS_ENABLED)
                remove(KEY_GEOLOCATION_ENABLED)
                remove(KEY_NO_MORE_DEMAND)
                remove(isFirstTimeHome)
                putInt(KEY_NB_OF_LAUNCH, 0)
                putBoolean("translatedByDefault", true)
            }
            removeAllPushNotifications()
            AnalyticsEvents.logEvent(AnalyticsEvents.EVENT_LOGOUT)
            mainActivity?.let {
                startActivity(Intent(this, PreOnboardingStartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                it.finish()
            }
        } ?: run {
            Timber.d("not needed to logout")
        }
    }

    // ----------------------------------
    // Push notifications and badge handling
    // ----------------------------------
    fun onPushNotificationReceived(pushNotificationMessage: PushNotificationMessage) {
        val content = pushNotificationMessage.content ?: return
        if (content.joinableId == 0L) {
            return
        }
        Handler(Looper.getMainLooper())
            .post {
                when (content.type) {
                    PushNotificationContent.TYPE_NEW_CHAT_MESSAGE -> {
                        if (mainActivity?.displayMessageOnCurrentEntourageInfoFragment(pushNotificationMessage) == true) {
                            //already displayed
                            removePushNotification(content, content.type)
                        }
                    }
                    PushNotificationContent.TYPE_JOIN_REQUEST_CANCELED ->                     //@TODO should we update current entourage info fragment ?
                        removePushNotification(
                            content,
                            PushNotificationContent.TYPE_NEW_JOIN_REQUEST
                        )
                }
            }
    }

    fun addPushNotification(pushNotificationMessage: PushNotificationMessage) {
        //TODO EntBottomNavigationView.increaseBadgeCount()
    }

    private fun removePushNotification(content: PushNotificationContent, contentType: String) {
        if (content.isEntourageRelated) {
            removePushNotification(
                content.joinableId,
                TimestampedObject.ENTOURAGE_CARD,
                content.userId,
                contentType
            )
        }
    }

    private fun removePushNotification(feedId: Long, feedType: Int, userId: Int, pushType: String?) {
        val count =
            PushNotificationManager.removePushNotification(feedId, feedType, userId, pushType)
        if (count > 0) {
            //TODO EntBottomNavigationView.decreaseBadgeCount()
        }
    }

    private fun removeAllPushNotifications() {
        PushNotificationManager.removeAllPushNotifications()
        // reset the badge count
        //TODO EntBottomNavigationView.resetBadgeCount()
    }

    companion object {
        // ----------------------------------
        // CONSTANTS
        // ----------------------------------
        const val KEY_TUTORIAL_DONE = "social.entourage.android.KEY_TUTORIAL_DONE"
        const val KEY_REGISTRATION_ID = "ENTOURAGE_REGISTRATION_ID"
        const val KEY_NOTIFICATIONS_ENABLED = "ENTOURAGE_NOTIFICATION_ENABLED_V8"
        const val KEY_GEOLOCATION_ENABLED = "ENTOURAGE_GEOLOCATION_ENABLED"
        //const val KEY_MIGRATION_V7_OK = "ENTOURAGE_MIGRATION_V7_OK"

        const val KEY_IS_FROM_ONBOARDING = "isFromOnboarding"
        const val KEY_ONBOARDING_USER_TYPE = "userType"
        const val KEY_ONBOARDING_SHOW_POP_FIRSTLOGIN = "isFirstLogin"
        const val KEY_NB_OF_LAUNCH = "nbOfLaunch"
        const val KEY_NO_MORE_DEMAND = "noMoreDemand"
        const val isFirstTimeHome = "noMoreDemand"

        // PREFS
        private const val PREF_KEY_ENTOURAGE = "ENTOURAGE_GCM_DATA"

        // ----------------------------------
        // MEMBERS
        // ----------------------------------
        private lateinit var instance: EntourageApplication
        fun get(): EntourageApplication {
            return instance
        }

        operator fun get(context: Context?): EntourageApplication {
            return (context?.applicationContext as? EntourageApplication) ?: get()
        }

        fun me(context: Context?): User? {
            return get(context).me()
        }

    }
}