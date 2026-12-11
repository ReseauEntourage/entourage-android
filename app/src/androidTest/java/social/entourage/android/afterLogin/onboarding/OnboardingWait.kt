package social.entourage.android.afterLogin.onboarding

import android.os.SystemClock

/**
 * Rejoue [block] jusqu'à ce qu'il ne lève plus d'exception, ou relance la dernière après
 * [timeoutMs]. Sert pour ce que l'idling resource OkHttp ne voit pas (Google Places,
 * redirections différées depuis l'accueil).
 */
internal fun <T> awaitAssertion(timeoutMs: Long = 10_000, block: () -> T): T {
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (true) {
        try {
            return block()
        } catch (e: Throwable) {
            if (SystemClock.elapsedRealtime() > deadline) throw e
            SystemClock.sleep(200)
        }
    }
}
