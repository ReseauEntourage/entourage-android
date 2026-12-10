package social.entourage.android.api

import okhttp3.Interceptor
import okhttp3.Response
import social.entourage.android.BuildConfig
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

object ApiErrorInterceptor : Interceptor {

    /**
     * Routes dont une erreur HTTP n'ouvre jamais l'écran d'erreur global : l'appelant l'absorbe lui-même.
     * « Votre prochain pas » (EN-9473) : une erreur du moteur de suggestion reste invisible
     * (`HomeSuggestionViewModel` garde le dernier contenu, l'envoi des gestes ignore toute erreur).
     * Chemins relatifs à `BuildConfig.ENTOURAGE_URL` : la route elle-même et tout ce qu'elle contient.
     */
    private val SILENT_ROUTES = listOf("next_steps")

    /** Une requête (méthode + chemin exact) dont l'erreur est absorbée par l'écran qui l'a lancée, le temps qu'il est ouvert. */
    private data class ScreenSilencedRoute(val method: String, val path: String)

    private val screenSilencedRoutes = CopyOnWriteArrayList<ScreenSilencedRoute>()

    /**
     * Pendant qu'un écran affiche lui-même l'échec d'une requête (message d'erreur à l'endroit où l'utilisateur agit),
     * l'écran d'erreur global ne doit pas le recouvrir. À appeler à l'ouverture de l'écran, avec [unsilence] à sa
     * fermeture. Ex. : message de présentation de l'écran de confirmation d'inscription (EN-9912).
     * @param path chemin relatif à `BuildConfig.ENTOURAGE_URL`, sans query.
     */
    fun silence(method: String, path: String) {
        screenSilencedRoutes.add(ScreenSilencedRoute(method.uppercase(), path))
    }

    fun unsilence(method: String, path: String) {
        screenSilencedRoutes.remove(ScreenSilencedRoute(method.uppercase(), path))
    }

    @Throws(IOException::class)
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url.toString()
        if (!url.startsWith(BuildConfig.ENTOURAGE_URL)) {
            return chain.proceed(request)
        }
        val response = chain.proceed(request)
        val code = response.code
        // 401 is handled by AuthenticationInterceptor (redirects to login)
        if (code != 401 && code in 400..599 && !isSilentRoute(url.removePrefix(BuildConfig.ENTOURAGE_URL)) &&
            !isSilencedByScreen(request.method, url.removePrefix(BuildConfig.ENTOURAGE_URL))
        ) {
            ApiErrorBus.emit(HttpApiError(code))
        }
        return response
    }

    private fun isSilencedByScreen(method: String, relativePath: String): Boolean {
        val path = relativePath.substringBefore('?').substringBefore('#')
        return screenSilencedRoutes.any { it.method == method.uppercase() && it.path == path }
    }

    /** [relativePath] : chemin sous l'URL de base, éventuellement suivi d'une query (`next_steps/current?x=1`). */
    private fun isSilentRoute(relativePath: String): Boolean {
        val path = relativePath.substringBefore('?').substringBefore('#')
        return SILENT_ROUTES.any { path == it || path.startsWith("$it/") }
    }
}
