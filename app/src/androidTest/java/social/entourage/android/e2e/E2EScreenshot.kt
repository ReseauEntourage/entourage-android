package social.entourage.android.e2e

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
 */
class E2EScreenshot(private val scenario: String) {

    fun shoot(label: String, settleMs: Long = 0) {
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
            device.waitForIdle(IDLE_TIMEOUT_MS)
            device.waitForWindowUpdate(null, WINDOW_UPDATE_TIMEOUT_MS)
            if (settleMs > 0) Thread.sleep(settleMs)

            if (device.takeScreenshot(file)) {
                Timber.tag("E2E").i("Screenshot: $scenario/$fileName")
            } else {
                Timber.tag("E2E").e("Failed to take screenshot: $scenario/$fileName")
            }
            // takeScreenshot fait perdre brievement le focus a la fenetre : sans cette pause, l'action
            // Espresso suivante peut echouer en RootViewWithoutFocusException.
            Thread.sleep(500)
        } catch (e: Exception) {
            Timber.tag("E2E").e(e, "Error taking screenshot: $scenario/$fileName")
        }
    }

    companion object {
        private val counters = HashMap<String, Int>()
        private val cleared: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())
        private const val IDLE_TIMEOUT_MS = 2_000L
        private const val WINDOW_UPDATE_TIMEOUT_MS = 800L

        /** Attente conseillée avant de capturer une carte Google (tuiles chargées en asynchrone). */
        const val MAP_SETTLE_MS = 3_000L
    }
}
