package social.entourage.android.e2e

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.espresso.assertion.ViewAssertions
import androidx.test.espresso.matcher.ViewMatchers
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assume.assumeTrue
import social.entourage.android.EntourageApplication
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Post
import social.entourage.android.events.details.feed.EventFeedActivity
import social.entourage.android.tools.utils.Const

/**
 * Socle commun des scénarios e2e du parcours participant (improve-event-journey : EN-9903, EN-9906, EN-9912).
 *
 * Données : le compte de test sur le staging. Les événements sont choisis dynamiquement dans la liste « à venir »
 * (jamais d'identifiant en dur) et un `assumeTrue` saute proprement le cas quand la donnée n'existe pas.
 * Tout ce qu'un test change sur le staging (inscription, message « Unit test … ») est défait dans `@After`.
 */
abstract class EventJourneyE2E : EntourageTestAfterLogin() {

    protected val device: UiDevice by lazy { UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()) }
    protected val eventsApi get() = EntourageApplication.get().apiModule.eventsRequest
    protected val meId: Int? get() = EntourageApplication.get().me()?.id

    private var airplaneTouched = false
    private var fontScaleTouched = false

    // ---------------------------------------------------------------- données du staging

    protected fun futureEvents(): List<Events> {
        checkUserIsLoggedIn()
        var last: Exception? = null
        repeat(4) {
            try {
                return runBlocking(Dispatchers.IO) {
                    eventsApi.getAllEvents(page = 1, per = 40, travelDistance = null, latitude = null, longitude = null, period = "future")
                        .execute().body()?.allEvents.orEmpty()
                }
            } catch (e: java.io.IOException) {
                last = e
                SystemClock.sleep(3_000)
            }
        }
        throw last!!
    }

    private fun Events.noLimit() = (metadata?.placeLimit ?: 0) == 0

    /** Événement à venir où le compte n'est ni inscrit ni organisateur. */
    protected fun visitorEvent(): Events? = futureEvents().firstOrNull { it.member != true && it.author?.userID != meId }

    /** Événement à rejoindre pour de vrai : sans limite de places, de préférence en présentiel (adresse sur la carte). */
    protected fun joinableEvent(): Events? {
        val all = futureEvents().filter { it.member != true && it.author?.userID != meId && it.noLimit() }
        return all.firstOrNull { it.online != true } ?: all.firstOrNull()
    }

    protected fun limitedPlacesEvent(): Events? =
        futureEvents().firstOrNull { it.member != true && it.author?.userID != meId && !it.noLimit() }

    protected fun ownEvent(): Events? = futureEvents().firstOrNull { it.author?.userID == meId }

    protected fun memberEvent(): Events? = futureEvents().firstOrNull { it.member == true && it.author?.userID != meId }

    protected fun requireEvent(event: Events?, what: String): Events {
        assumeTrue("Donnée absente sur le staging : $what", event != null)
        return event!!
    }

    protected fun leaveIfJoined(eventId: Int) {
        runCatching {
            val e = eventsApi.getEvent(eventId.toString()).execute().body()?.event
            if (e?.member == true && e.author?.userID != meId) eventsApi.leaveEvent(eventId).execute()
        }
    }

    protected fun isMemberNow(eventId: Int): Boolean =
        runCatching { eventsApi.getEvent(eventId.toString()).execute().body()?.event?.member == true }.getOrDefault(false)

    protected fun myPosts(eventId: Int, startsWith: String): List<Post> = runCatching {
        eventsApi.getEventPosts(eventId, 1, 50).execute().body()?.posts.orEmpty()
            .filter { it.user?.userId == meId && it.content?.startsWith(startsWith) == true }
    }.getOrDefault(emptyList())

    protected fun deleteMyPosts(eventId: Int, startsWith: String) {
        myPosts(eventId, startsWith).forEach { p -> p.id?.let { runCatching { eventsApi.deleteEventPost(eventId, it).execute() } } }
    }

    // ---------------------------------------------------------------- pages

    protected fun launchEvent(eventId: Int, awaitName: Boolean = true): ActivityScenario<EventFeedActivity> {
        val intent = Intent(androidx.test.core.app.ApplicationProvider.getApplicationContext(), EventFeedActivity::class.java)
            .putExtra(Const.EVENT_ID, eventId)
        val scenario = ActivityScenario.launch<EventFeedActivity>(intent)
        scenario.onActivity { activity -> super.setUp(activity) }
        if (awaitName) {
            Espresso.onView(ViewMatchers.withId(R.id.event_name)).check(ViewAssertions.matches(ViewMatchers.isDisplayed()))
            // Les blocs dépendent du rôle, connu une fois l'événement chargé.
            SystemClock.sleep(2_500)
        }
        return scenario
    }

    protected fun visibility(id: Int, expected: ViewMatchers.Visibility) =
        Espresso.onView(ViewMatchers.withId(id)).check(ViewAssertions.matches(ViewMatchers.withEffectiveVisibility(expected)))

    // ---------------------------------------------------------------- UiAutomator

    protected fun hasText(text: String) = device.hasObject(By.text(text))
    protected fun hasTextContaining(text: String) = device.hasObject(By.textContains(text))
    protected fun waitText(text: String, ms: Long = 10_000) = device.wait(Until.hasObject(By.text(text)), ms)
    protected fun waitTextContaining(text: String, ms: Long = 10_000) = device.wait(Until.hasObject(By.textContains(text)), ms)

    protected fun swipeUp() =
        device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 20)

    protected fun swipeDown() =
        device.swipe(device.displayWidth / 2, device.displayHeight / 4, device.displayWidth / 2, device.displayHeight * 3 / 4, 20)

    /**
     * Fait défiler la page vers le bas jusqu'à ce que [text] soit à l'écran, puis le remonte s'il est dans le bas de
     * l'écran : le bouton « Participer » flotte en bas de la page et intercepterait un clic sur [text].
     */
    protected fun scrollToText(text: String, contains: Boolean = false, maxSwipes: Int = 12): Boolean {
        val selector = if (contains) By.textContains(text) else By.text(text)
        var tries = 0
        while (!device.hasObject(selector) && tries < maxSwipes) {
            swipeUp()
            tries++
        }
        repeat(2) {
            val top = device.findObject(selector)?.visibleBounds?.centerY() ?: return@repeat
            if (top < device.displayHeight * 0.6) return@repeat
            val x = device.displayWidth / 2
            device.swipe(x, device.displayHeight * 2 / 3, x, device.displayHeight / 3, 20)
            device.waitForIdle()
        }
        return device.hasObject(selector)
    }

    protected fun scrollToTop() {
        repeat(6) { swipeDown() }
    }

    protected fun clickText(text: String): Boolean {
        val node = device.findObject(By.text(text)) ?: return false
        node.click()
        return true
    }

    /** Position verticale de la dernière occurrence de [text] à l'écran (une ligne peut aussi figurer plus haut, ex. un lien du bandeau). */
    protected fun topOf(text: String): Int? = device.findObjects(By.text(text)).maxOfOrNull { it.visibleBounds.top }

    // ---------------------------------------------------------------- activités

    protected fun resumedActivity(): Activity? {
        var found: Activity? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            found = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()
        }
        return found
    }

    protected fun waitForResumed(type: Class<out Activity>, ms: Long = 15_000): Boolean {
        val end = SystemClock.elapsedRealtime() + ms
        while (SystemClock.elapsedRealtime() < end) {
            if (type.isInstance(resumedActivity())) return true
            SystemClock.sleep(300)
        }
        return false
    }

    // ---------------------------------------------------------------- réseau, taille de texte

    protected fun setAirplane(on: Boolean) {
        airplaneTouched = true
        device.executeShellCommand("cmd connectivity airplane-mode ${if (on) "enable" else "disable"}")
        // Sur un vrai téléphone, le Wi-Fi reste allumé en mode avion s'il y a déjà été activé : on le coupe aussi
        val state = if (on) "disable" else "enable"
        device.executeShellCommand("svc wifi $state")
        device.executeShellCommand("svc data $state")
        SystemClock.sleep(2_500)
    }

    /** Exécute [block] sans réseau ; le réseau est toujours rétabli, puis attendu. */
    protected fun withoutNetwork(block: () -> Unit) {
        setAirplane(true)
        try {
            block()
        } finally {
            setAirplane(false)
            waitOnline()
        }
    }

    protected fun waitOnline(): Boolean {
        repeat(40) {
            val ok = runCatching {
                eventsApi.getAllEvents(page = 1, per = 1, travelDistance = null, latitude = null, longitude = null, period = "future")
                    .execute().isSuccessful
            }.getOrDefault(false)
            if (ok) return true
            SystemClock.sleep(1_000)
        }
        return false
    }

    protected fun setFontScale(scale: String) {
        fontScaleTouched = true
        device.executeShellCommand("settings put system font_scale $scale")
        SystemClock.sleep(1_500)
    }

    @After
    fun restoreDeviceSettings() {
        if (airplaneTouched) {
            device.executeShellCommand("cmd connectivity airplane-mode disable")
            waitOnline()
        }
        if (fontScaleTouched) device.executeShellCommand("settings put system font_scale 1.0")
        device.setOrientationNatural()
    }
}

/** Identifiant non nul d'un événement renvoyé par l'API. */
val Events.eid: Int get() = requireNotNull(id) { "Événement sans identifiant" }
