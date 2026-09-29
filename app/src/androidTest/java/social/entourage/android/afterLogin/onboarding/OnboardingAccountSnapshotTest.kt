package social.entourage.android.afterLogin.onboarding

import androidx.collection.ArrayMap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.EntourageApplication
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.api.model.Interest
import social.entourage.android.api.model.User

/**
 * Vérifie que [OnboardingAccountSnapshot] remet le compte de test dans son état d'origine :
 * les scénarios d'onboarding reposent sur cette garantie pour ne pas polluer le compte partagé.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingAccountSnapshotTest : EntourageTestAfterLogin() {

    @Before
    fun customSetUp() {
        super.setUp(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun restoreBringsAccountBackToSnapshot() {
        val snapshot = OnboardingAccountSnapshot.take()

        val otherGoal = if (snapshot.goal == User.USER_GOAL_NEIGHBOUR) User.USER_GOAL_ALONE else User.USER_GOAL_NEIGHBOUR
        val otherInterests = if (Interest.sport in snapshot.interests) snapshot.interests - Interest.sport else snapshot.interests + Interest.sport
        val otherDistance = if (snapshot.travelDistance == 42) 43 else 42
        try {
            val modified = runBlocking(Dispatchers.IO) {
                EntourageApplication.get().apiModule.userRequest.updateUser(
                    ArrayMap<String, Any>().apply {
                        put("user", ArrayMap<String, Any>().apply {
                            put("goal", otherGoal)
                            put("interests", otherInterests)
                            put("travel_distance", otherDistance)
                        })
                    }
                ).execute().isSuccessful
            }
            assertTrue("La modification du compte de test a échoué", modified)
            assertFalse(
                "Le compte devrait différer de l'instantané après modification",
                snapshot.matches(OnboardingAccountSnapshot.fetchMe())
            )
        } finally {
            snapshot.restore()
        }

        assertTrue(
            "Le compte relu après restauration doit correspondre à l'instantané",
            snapshot.matches(OnboardingAccountSnapshot.fetchMe())
        )
    }
}
