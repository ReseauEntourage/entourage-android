package social.entourage.android.deeplinks

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.util.Linkify
import android.widget.TextView
import androidx.core.net.toUri
import social.entourage.android.BuildConfig
import social.entourage.android.MainActivity
import social.entourage.android.notifications.EntourageFirebaseMessagingService
import java.util.Locale

/**
 * Handles custom scheme deep links received by the app (entourage://, entourage-debug://, etc.)
 *
 * Supported Custom Scheme Routes:
 * - `guide` / `app` -> Show Guide / Home
 * - `events` / `outings` -> Show Events
 * - `profile` / `badge` / `badges` -> Show Profile / Badges
 * - `create-action` / `contributions` / `solicitations` -> Show Actions / Create Action
 * - `tutorial` -> Show Onboarding Tutorial
 * - `guidemap` / `map` -> Show Guide Map
 * - `webview?url={url}` -> Show In-App WebView
 * - `groups` / `neighborhoods` -> Show Groups
 */
object DeepLinksManager {
    // ----------------------------------
    // ATTRIBUTES
    // ----------------------------------
    private var intent: Intent? = null
    private var currentUri: Uri? = null
    // ----------------------------------
    // DEEP LINK HANDLING
    // ----------------------------------

    /**
     * Handles the current deep link, and sets it to null if successfully
     * @param activity
     */
    fun handleCurrentDeepLink(activity: MainActivity) {
        intent?.let {
            currentUri = it.data
            it.data?.scheme?.let { scheme ->
                if (scheme.startsWith(BuildConfig.DEEP_LINKS_SCHEME)) {
                    handleEntourageDeepLink(activity)
                } else {
                    handleHttpDeepLink(activity)
                }
            } ?: run {
                intent = null
            }
        }
    }

    /**
     * Handles deeplinks with format "entourage:// *"
     * @param activity
     */
    private fun handleEntourageDeepLink(activity: MainActivity) {
        val host = currentUri?.host
        if (host == null) {
            intent = null
            return
        }
        handleDeepLink(activity, host.lowercase(Locale.ROOT), currentUri?.pathSegments)
    }

    /**
     * Handles the deeplinks with format "http(s)://www.entourage.social/deeplink/..."
     * @param activity
     */
    private fun handleHttpDeepLink(activity: MainActivity) {
        currentUri?.let {
            val pathSegments: ArrayList<String> = ArrayList(it.pathSegments)
            if (pathSegments.size >= 2) {
                val requestedView = pathSegments[0]
                val key = pathSegments[1]
                if (requestedView.equals(DeepLinksView.DEEPLINK.view, ignoreCase = true)) {
                    //path like /deeplink/key/...
                    //Remove the requested view and the key from path segments
                    pathSegments.removeAt(0)
                    pathSegments.removeAt(0) // zero, because it was shifted when we removed requestedview
                    //Handle the deep link
                    handleDeepLink(activity, key, pathSegments)
                    return  // we don't suppress the intent in this case
                }
            }
        }
        intent = null
    }

    private fun handleDeepLink(activity: MainActivity, key: String, pathSegments: List<String>?) {
        /*if (key == DeepLinksView.FEED.view) {
            activity.showFeed()
            if (pathSegments != null && pathSegments.isNotEmpty()) {
                if (DeepLinksView.FILTERS.view.equals(pathSegments[0], ignoreCase = true)) {
                    //TODO: ??? activity.showMapFilters()
                }
            }
        } else*/
        if (key == DeepLinksView.BADGE.view) {
            activity.showProfile()
        } else if (key == DeepLinksView.WEBVIEW.view) {
            try {
                currentUri?.getQueryParameter("url")?.let { urlToOpen ->
                    val url  = if (!urlToOpen.lowercase(Locale.ROOT).startsWith("http")) {
                        "https://$urlToOpen"
                    } else urlToOpen
                    activity.showFeed()
                    activity.showWebView(url)
                }
            } catch (_: Exception) {
            }
        } else if (key == DeepLinksView.PROFILE.view) {
            activity.showProfile()
        } else if (key == DeepLinksView.GUIDE.view) {
            activity.showGuide()
        } else if (key == DeepLinksView.EVENTS.view) {
            activity.showEvents()
        } else if (key == DeepLinksView.CREATE_ACTION.view) {
            activity.showActionsTab()
        } else if (key == DeepLinksView.ENTOURAGE.view || key == DeepLinksView.ENTOURAGES.view || key == DeepLinksView.APPLINK_ACTION.view) {
            if (!pathSegments.isNullOrEmpty()) {
                //TODO EntBus.post(OnFeedItemInfoViewRequestedEvent(TimestampedObject.ENTOURAGE_CARD, "", pathSegments[0]))
            }
            //TODO check if it is working ??
        } else if (key == DeepLinksView.TUTORIAL.view) {
            activity.showTutorial(true)
        }
        else if (key == DeepLinksView.GUIDE_MAP.view) {
            activity.showGuideMap()
        }
        intent = null
    }

    /**
     * Enum that contains the keywords our [DeepLinksManager] can manage
     */
    enum class DeepLinksView(val view: String) {
        DEEPLINK("deeplink"),
        ENTOURAGE("entourage"),
        ENTOURAGES("entourages"),
        //FEED("feed"),
        BADGE("badge"),
        WEBVIEW("webview"),
        PROFILE("profile"),
        //FILTERS("filters"),
        EVENTS("events"),
        GUIDE("guide"),
        CREATE_ACTION("create-action"),
        TUTORIAL("tutorial"),
        GUIDE_MAP("guidemap"),
        /** Fiche « Bon à savoir » : `/app/event-sheets/<identifiant>`. */
        EVENT_SHEETS("event-sheets"),
        APPLINK_ACTION("actions"); //Deeplink from https web link
    }

    /**
     * Linkify the textview, by adding the app deep link
     * @param textView textview to be linkified
     */
    fun linkify(textView: TextView) {
        // Linkify.ALL is deprecated because it includes the non-functional MAP_ADDRESSES mask.
        Linkify.addLinks(
            textView,
            Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES or Linkify.PHONE_NUMBERS
        )
        /*Not working
        val pattern = Pattern.compile(BuildConfig.DEEP_LINKS_SCHEME + "://\\S+")
        Linkify.addLinks(textView, pattern, null)
        */
    }

    fun storeIntent(newIntent: Intent) {
        val extras: Bundle? = newIntent.extras
        if (Intent.ACTION_VIEW == newIntent.action) {
            // Save the deep link intent
            intent = newIntent
        } else if (extras != null && extras.containsKey(EntourageFirebaseMessagingService.KEY_CTA)) {
            intent = Intent(Intent.ACTION_VIEW, extras.getString(
                EntourageFirebaseMessagingService.KEY_CTA)?.toUri())
        }
    }

    fun resolveKey(uriString: String): String? {
        if (uriString.isBlank()) return null
        val scheme = uriString.substringBefore("://", "").lowercase(Locale.ROOT)
        if (scheme.isEmpty()) return null

        if (scheme.contains(BuildConfig.DEEP_LINKS_SCHEME.lowercase(Locale.ROOT))) {
            val hostAndPath = uriString.substringAfter("://")
            val host = hostAndPath.substringBefore("/").substringBefore("?").substringBefore("#")
            return if (host.isNotEmpty()) host.lowercase(Locale.ROOT) else null
        } else if (scheme == "http" || scheme == "https") {
            val pathAndQuery = uriString.substringAfter("://").substringAfter("/", "")
            val path = pathAndQuery.substringBefore("?").substringBefore("#")
            val segments = path.split("/").filter { it.isNotEmpty() }
            if (segments.isNotEmpty()) {
                if (segments[0].equals(DeepLinksView.DEEPLINK.view, ignoreCase = true) && segments.size >= 2) {
                    return segments[1].lowercase(Locale.ROOT)
                } else if (segments[0].equals("app", ignoreCase = true)) {
                    if (segments.size == 1) return DeepLinksView.GUIDE.view
                    return mapAppPathSegmentToKey(segments)
                }
            }
        }
        return null
    }

    private fun mapAppPathSegmentToKey(segments: List<String>): String {
        val firstSegment = segments[1].lowercase(Locale.ROOT)
        return when (firstSegment) {
            "groups", "neighborhoods" -> if (segments.size > 2) DeepLinksView.ENTOURAGE.view else DeepLinksView.ENTOURAGES.view
            "outings" -> DeepLinksView.EVENTS.view
            "contributions", "solicitations" -> DeepLinksView.CREATE_ACTION.view
            "map", "chart-event", "conversation-message" -> DeepLinksView.GUIDE_MAP.view
            "badges" -> DeepLinksView.BADGE.view
            "resources" -> DeepLinksView.GUIDE.view
            "users", "user" -> DeepLinksView.PROFILE.view
            "welcome-video" -> DeepLinksView.GUIDE.view
            else -> firstSegment
        }
    }

    fun resolveDeepLinkView(uriString: String): DeepLinksView? {
        val key = resolveKey(uriString) ?: return null
        return DeepLinksView.entries.find { it.view.equals(key, ignoreCase = true) }
    }

    fun findFirstDeeplinkInText(content: String): String? {
        val patternDeepLink  = (BuildConfig.DEEP_LINKS_SCHEME + "://\\S+").toRegex()
        patternDeepLink.find(content)?.let {
            return it.value
        }
        val patternHTTPDeepLink  = ("http.?://"+BuildConfig.DEEP_LINKS_URL + "/deeplink/\\S+").toRegex()
        patternHTTPDeepLink.find(content)?.let {
            return it.value
        }
        val patternHTTPWWWDeepLink  = ("http.?://www\\."+BuildConfig.DEEP_LINKS_URL + "/deeplink/\\S+").toRegex()
        patternHTTPWWWDeepLink.find(content)?.let {
            return it.value
        }
        val patternHTTPEntourage  = ("http.?://www\\."+BuildConfig.DEEP_LINKS_URL + "/entourage\\S+").toRegex()
        patternHTTPEntourage.find(content)?.let {
            return it.value
        }
        return null
    }
}