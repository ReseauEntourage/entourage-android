package social.entourage.android.e2e

import android.os.Build
import android.os.SystemClock
import android.view.inspector.WindowInspector
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import timber.log.Timber
import java.io.File

/**
 * Prend un screenshot du device à chaque étape d'un scénario E2E.
 * Les fichiers sont écrits sur le device sous /sdcard/Download/test_screenshot/<scenario>/
 * puis récupérés sur la machine hôte (dossier test_screenshot/ à la racine du projet)
 * via la tâche gradle `pullE2EScreenshots`.
 *
 * - Numérotation partagée par scénario sur tout le run (les tests tournent dans un seul
 *   process) : deux tests d'une même classe n'écrivent plus le même nom de fichier.
 * - Le dossier du scénario est vidé à sa première capture du run : il ne garde jamais de
 *   captures d'un run précédent.
 * - Avant la capture, on attend que l'écran soit stable (UI au repos, fenêtre redessinée) :
 *   sans cela la capture partait juste après un clic et montrait encore l'écran précédent.
 *   [settleMs] ajoute une attente pour ce qui charge en asynchrone (tuiles de carte, vidéo).
 * - Désactivable pour un run rapide : argument d'instrumentation `screenshots=false`
 *   (`-e screenshots false`, ou `-Pandroid.testInstrumentationRunnerArguments.screenshots=false`).
 */
class E2EScreenshot(private val scenario: String) {

    fun shoot(label: String, settleMs: Long = 0) {
        if (!enabled) return
        val index = synchronized(counters) {
            val next = (counters[scenario] ?: 0) + 1
            counters[scenario] = next
            next
        }
        val safeLabel = label.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val fileName = "%02d_%s.png".format(index, safeLabel)
        val storageDir = File("/sdcard/Download/test_screenshot/$scenario")

        try {
            if (cleared.add(scenario)) storageDir.deleteRecursively()
            if (!storageDir.exists()) {
                storageDir.mkdirs()
            }
            val file = File(storageDir, fileName)
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

            // Attentes bornées : une animation infinie (carte, chargement) ne bloque pas le test.
            // L'attente de redessin rend la main dès qu'il arrive ; sur un écran déjà stable elle va au
            // bout du délai (cas le plus fréquent), d'où un délai court.
            device.waitForIdle(IDLE_TIMEOUT_MS)
            device.waitForWindowUpdate(null, WINDOW_UPDATE_TIMEOUT_MS)
            if (settleMs > 0) Thread.sleep(settleMs)

            if (device.takeScreenshot(file)) {
                Timber.tag("E2E").i("Screenshot: $scenario/$fileName")
            } else {
                Timber.tag("E2E").e("Failed to take screenshot: $scenario/$fileName")
            }
            // takeScreenshot fait perdre brievement le focus a la fenetre : sans cette attente, l'action
            // Espresso suivante peut echouer en RootViewWithoutFocusException.
            waitForWindowFocus()
        } catch (e: Exception) {
            Timber.tag("E2E").e(e, "Error taking screenshot: $scenario/$fileName")
        }
    }

    /**
     * Rend la main dès qu'une fenêtre de l'app a de nouveau le focus (activité ou dialogue), au plus
     * [FOCUS_TIMEOUT_MS]. Avant Android 10, pas d'accès aux fenêtres : pause fixe.
     */
    private fun waitForWindowFocus() {
        Thread.sleep(FOCUS_MIN_PAUSE_MS)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Thread.sleep(LEGACY_FOCUS_PAUSE_MS)
            return
        }
        val deadline = SystemClock.elapsedRealtime() + FOCUS_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            var focused = false
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                focused = WindowInspector.getGlobalWindowViews().any { it.hasWindowFocus() }
            }
            if (focused) return
            Thread.sleep(50)
        }
    }

    companion object {
        private val counters = HashMap<String, Int>()
        private val cleared: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
        private val enabled: Boolean by lazy {
            InstrumentationRegistry.getArguments().getString("screenshots", "true").toBoolean()
        }
        private const val IDLE_TIMEOUT_MS = 2_000L
        private const val WINDOW_UPDATE_TIMEOUT_MS = 250L
        private const val FOCUS_MIN_PAUSE_MS = 100L
        private const val FOCUS_TIMEOUT_MS = 1_000L
        private const val LEGACY_FOCUS_PAUSE_MS = 400L

        /** Attente conseillée avant de capturer une carte Google (tuiles chargées en asynchrone). */
        const val MAP_SETTLE_MS = 3_000L
    }
}
