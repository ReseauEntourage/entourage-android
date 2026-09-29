package social.entourage.android.afterLogin.onboarding

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import androidx.collection.ArrayMap
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasComponent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.EntourageApplication
import social.entourage.android.MainActivity
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.enhanced_onboarding.EnhancedOnboarding
import social.entourage.android.onboarding.onboard.OnboardingStartActivity

/**
 * Redirections automatiques de l'accueil (HomeFragment.runHomeEntryGatingIfNeeded) vers la
 * suite de l'onboarding, pour un utilisateur déjà connecté à qui il manque des informations.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingHomeRedirectionTest : EntourageTestAfterLogin() {

    // Sans permission, l'accueil présente d'abord la demande de notifications
    @get:Rule
    val permissionRule: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private lateinit var snapshot: OnboardingAccountSnapshot

    @Before
    fun customSetUp() {
        super.setUp(ApplicationProvider.getApplicationContext())
        checkUserIsLoggedIn()
        snapshot = OnboardingAccountSnapshot.take()
        EntourageApplication.get().sharedPreferences.edit(commit = true) {
            putBoolean(OnboardingAccountSnapshot.PREF_GATING_NOTIF_SHOWN, true)
        }
    }

    @After
    fun customTearDown() {
        snapshot.restore()
    }

    /** 2a : onboarding enrichi ni présenté ni terminé → l'accueil l'ouvre. */
    @Test
    fun homeOpensEnhancedOnboardingWhenNotCompleted() {
        EntourageApplication.get().sharedPreferences.edit(commit = true) {
            putBoolean(OnboardingAccountSnapshot.PREF_GATING_ZONE_SHOWN, true)
        }
        forceOnboarding(done = false)
        intending(hasComponent(EnhancedOnboarding::class.java.name))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))

        ActivityScenario.launch(MainActivity::class.java).use {
            awaitAssertion(timeoutMs = 15_000) {
                intended(hasComponent(EnhancedOnboarding::class.java.name))
            }
        }
    }

    /** 2b : compte sans goal → l'accueil rouvre l'inscription à l'étape 3 (choix du profil). */
    @Test
    fun homeOpensProfileStepWhenGoalIsMissing() {
        val goalCleared = runBlocking(Dispatchers.IO) {
            EntourageApplication.get().apiModule.userRequest.updateUser(
                ArrayMap<String, Any>().apply {
                    put("user", ArrayMap<String, Any>().apply { put("goal", "") })
                }
            ).execute().isSuccessful
        } && OnboardingAccountSnapshot.fetchMe().goal.isNullOrBlank()
        assumeTrue("Le backend n'accepte pas de vider le goal du compte de test", goalCleared)

        EntourageApplication.get().sharedPreferences.edit(commit = true) {
            remove(OnboardingAccountSnapshot.PREF_GATING_ZONE_SHOWN)
        }
        forceOnboarding(done = true)
        intending(hasComponent(OnboardingStartActivity::class.java.name))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))

        ActivityScenario.launch(MainActivity::class.java).use {
            awaitAssertion(timeoutMs = 15_000) {
                intended(hasComponent(OnboardingStartActivity::class.java.name))
            }
            assertEquals(3, OnboardingStartActivity.FRAGMENT_NUMBER)
        }
    }
}
