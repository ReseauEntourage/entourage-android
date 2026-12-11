package social.entourage.android.afterLogin.onboarding

import androidx.collection.ArrayMap
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import social.entourage.android.EntourageApplication
import social.entourage.android.api.model.User
import social.entourage.android.enhanced_onboarding.EnhancedOnboarding
import social.entourage.android.home.HomeFragment
import social.entourage.android.onboarding.onboard.OnboardingStartActivity
import timber.log.Timber

/**
 * Instantané de l'état du compte de test que les écrans d'onboarding modifient côté serveur
 * (goal, adresse principale, rayon, intérêts, préoccupations, engagements, disponibilités)
 * et des préférences locales du garde-fou de l'accueil.
 *
 * Le compte (TEST_ACCOUNT_LOGIN) est partagé avec les scénarios e2e : chaque test qui passe
 * par l'onboarding doit appeler [take] dans son @Before et [restore] dans son @After.
 * Le mot de passe n'est jamais touché.
 */
class OnboardingAccountSnapshot private constructor(
    val goal: String?,
    val address: User.Address?,
    val travelDistance: Int?,
    val interests: List<String>,
    val concerns: List<String>,
    val involvements: List<String>,
    val availability: Map<String, List<String>>,
    private val prefs: Map<String, Boolean?>,
) {

    /** Restaure le compte et les préférences, puis vérifie la relecture serveur. */
    fun restore() {
        val userMap = ArrayMap<String, Any>().apply {
            goal?.let { put("goal", it) }
            travelDistance?.let { put("travel_distance", it) }
            put("interests", interests)
            put("concerns", concerns)
            put("involvements", involvements)
            put("availability", availability)
        }
        val (userOk, addressOk) = try {
            val userOk = runBlocking(Dispatchers.IO) {
                userRequest().updateUser(ArrayMap<String, Any>().apply { put("user", userMap) })
                    .execute().isSuccessful
            }
            val addressOk = address?.let { restoreAddress(it) } ?: true
            userOk to addressOk
        } finally {
            restorePrefs()
            OnboardingStartActivity.FRAGMENT_NUMBER = 0
            EnhancedOnboarding.isAssociationFromSummary = null
        }

        val restored = userOk && addressOk && matches(fetchMe())
        if (restored) {
            EntourageApplication.get().me()?.let { cachedUser ->
                cachedUser.goal = goal
                cachedUser.address = address
                cachedUser.travelDistance = travelDistance
                cachedUser.interests = ArrayList(interests)
                cachedUser.concerns = ArrayList(concerns)
                cachedUser.involvements = ArrayList(involvements)
                cachedUser.availability = availability
                EntourageApplication.get().authenticationController.saveUser(cachedUser)
            }
        }
        if (!restored) {
            Timber.e("Restauration du compte de test incomplète (user=$userOk, adresse=$addressOk)")
            throw IllegalStateException("Restauration du compte de test incomplète (user=$userOk, adresse=$addressOk)")
        }
    }

    /** Vrai si l'utilisateur relu sur le serveur correspond à cet instantané. */
    fun matches(user: User): Boolean {
        return user.goal.orEmpty() == goal.orEmpty() &&
            user.travelDistance == travelDistance &&
            user.interests.toSet() == interests.toSet() &&
            user.concerns.toSet() == concerns.toSet() &&
            user.involvements.toSet() == involvements.toSet() &&
            user.availability == availability &&
            user.address?.displayAddress == address?.displayAddress
    }

    private fun restoreAddress(address: User.Address): Boolean {
        val body = ArrayMap<String, Any>().apply {
            put("address", ArrayMap<String, Any>().apply {
                put("latitude", address.latitude)
                put("longitude", address.longitude)
                put("place_name", address.displayAddress)
            })
        }
        return runBlocking(Dispatchers.IO) {
            userRequest().updatePrimaryAddressLocation(body).execute().isSuccessful
        }
    }

    private fun restorePrefs() {
        EntourageApplication.get().sharedPreferences.edit(commit = true) {
            prefs.forEach { (key, value) ->
                if (value == null) remove(key) else putBoolean(key, value)
            }
        }
    }

    companion object {
        /** Clé privée de HomeFragment (garde-fou goal/zone, à usage unique). */
        const val PREF_GATING_ZONE_SHOWN = "PREF_GATING_ZONE_SHOWN"

        /** Clé privée de HomeFragment (demande de notifications, vérifiée avant l'onboarding enrichi). */
        const val PREF_GATING_NOTIF_SHOWN = "PREF_GATING_NOTIF_SHOWN"

        private val GATING_PREFS = listOf(
            PREF_GATING_ZONE_SHOWN,
            PREF_GATING_NOTIF_SHOWN,
            HomeFragment.PREF_GATING_ENHANCED_ONBOARDING_SHOWN,
            HomeFragment.PREF_ENHANCED_ONBOARDING_COMPLETED,
            EnhancedOnboarding.PREF_IS_ASSOCIATION_FROM_SUMMARY,
        )

        private fun userRequest() = EntourageApplication.get().apiModule.userRequest

        /** Relit l'utilisateur connecté depuis le serveur. */
        fun fetchMe(): User {
            val meId = EntourageApplication.get().me()?.id
                ?: throw IllegalStateException("Aucun utilisateur connecté")
            return runBlocking(Dispatchers.IO) {
                userRequest().getUser(meId.toString()).execute().body()?.user
            } ?: throw IllegalStateException("Impossible de relire l'utilisateur $meId")
        }

        fun take(): OnboardingAccountSnapshot {
            val user = fetchMe()
            val sharedPrefs = EntourageApplication.get().sharedPreferences
            return OnboardingAccountSnapshot(
                goal = user.goal,
                address = user.address,
                travelDistance = user.travelDistance,
                interests = user.interests.toList(),
                concerns = user.concerns.toList(),
                involvements = user.involvements.toList(),
                availability = user.availability.toMap(),
                prefs = GATING_PREFS.associateWith { key ->
                    if (sharedPrefs.contains(key)) sharedPrefs.getBoolean(key, false) else null
                },
            )
        }
    }
}
