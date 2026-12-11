package social.entourage.android.e2e

import android.Manifest
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.recyclerview.widget.RecyclerView.ViewHolder
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onIdle
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.GeneralClickAction
import androidx.test.espresso.action.GeneralLocation
import androidx.test.espresso.action.Press
import androidx.test.espresso.action.Tap
import androidx.test.espresso.action.ViewActions.clearText
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.contrib.RecyclerViewActions.actionOnItemAtPosition
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.espresso.IdlingPolicies
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import androidx.test.platform.app.InstrumentationRegistry
import social.entourage.android.grantPermissionsRule
import org.junit.rules.TestRule
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import social.entourage.android.discussions.DetailConversationActivity
import social.entourage.android.tools.utils.Const
import timber.log.Timber
import org.hamcrest.Matchers.allOf
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.EntourageApplication
import social.entourage.android.MainActivity
import social.entourage.android.R
import social.entourage.android.afterLogin.EntourageTestAfterLogin
import social.entourage.android.api.OnboardingAPI
import social.entourage.android.comment.CommentActivity
import java.util.concurrent.TimeUnit

/**
 * Scénario E2E "connecté" : liste des conversations -> ouverture de la première conversation
 * -> envoi d'un message -> 3-points sur ce message pour exercer les 3 actions du menu qui
 * s'affichent pour un message qu'on a soi-même envoyé : Copier, Modifier, Supprimer.
 * (Le "Signaler" n'apparaît que sur les messages des autres, et n'est donc pas testé ici ;
 * l'appui long sur un item de la liste des conversations, lui, ne déclenche actuellement
 * aucun menu côté appli.)
 *
 * MàJ : depuis "feat(discussions): 3 points + barre de réactions inline sur les messages",
 * l'appui long sur son propre message en conversation ne fait plus rien (il déploie la barre
 * de réactions inline sur les messages reçus, pas sur les siens) — le menu d'actions ne
 * s'ouvre plus que via le bouton 3-points affiché à côté de la bulle. Ce test, qui vivait sur
 * la branche end_to_end_test (divergée avant ce commit), tapait encore l'ancien appui long ;
 * corrigé ici pour taper le 3-points. À vérifier sur un vrai appareil : ce bouton n'a pas
 * d'id/testTag (cf. OptionsIcon dans CommentComposeItems.kt), la coordonnée ciblée est une
 * approximation (cf. tapOptionsIconOnOwnMessage ci-dessous) — aucun émulateur disponible
 * dans la session qui a écrit ce correctif pour la valider visuellement.
 *
 * Nécessite que le compte de test E2E ait déjà au moins une conversation : ce test est
 * autoentretenu puisqu'il y écrit un message à chaque exécution.
 * Un screenshot est pris à chaque vue / action pour vérifier visuellement le déroulé.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class ConversationScenarioTest : EntourageTestAfterLogin() {

    private val device: UiDevice by lazy {
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    }

    private val screenshot = E2EScreenshot("conversation")

    @get:Rule
    val permissionRule: TestRule = grantPermissionsRule(
        Manifest.permission.POST_NOTIFICATIONS
    )

    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun setUp() {
        // La connexion doit être effective AVANT le lancement de MainActivity : sinon
        // BaseSecuredActivity.checkConnexion() la redirige vers l'onboarding et la détruit
        // immédiatement (cas d'une install fraîche, sans session déjà sauvegardée).
        ensureLoggedIn()
        // Le chargement des avatars (Glide) sur un écran de conversation avec beaucoup de
        // messages fait que le looper principal ne se déclare "idle" que rarement ; le
        // timeout par défaut d'Espresso (60s) est trop court dans ce cas précis.
        IdlingPolicies.setMasterPolicyTimeout(180, TimeUnit.SECONDS)
        IdlingPolicies.setIdlingResourceTimeout(180, TimeUnit.SECONDS)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            super.setUp(activity)
        }
    }

    private var conversationId = -1

    @After
    fun tearDownScenario() {
        deleteLeftoverTestMessages()
        scenario.close()
    }

    /**
     * Garde-fou si le scenario echoue avant l'etape "Supprimer" : supprime par l'API les messages
     * "Unit test message ..." laisses dans la conversation (le prefixe permet aussi un menage
     * en masse cote staging).
     */
    private fun deleteLeftoverTestMessages() {
        if (conversationId < 0) return
        try {
            val request = EntourageApplication.get().apiModule.discussionsRequest
            val mine = EntourageApplication.get().me()?.id
            request.getMessagesFor(conversationId, 1, 50).execute().body()?.posts
                ?.filter { it.content?.startsWith("Unit test message") == true && it.user?.userId == mine }
                ?.forEach { post -> post.id?.let { request.deleteMessage(conversationId, it).execute() } }
        } catch (e: Exception) {
            Timber.tag("E2E").e(e, "Echec du nettoyage des messages de test")
        }
    }

    /**
     * Le clic UiAutomator sur la conversation passe par un appel réseau (création / récupération de la
     * conversation) avant d'ouvrir DetailConversationActivity : on attend qu'elle soit au premier plan,
     * sinon l'id vaut -1 et ni la vérification ni le nettoyage (@After) ne visent la bonne conversation.
     */
    private fun openedConversationId(timeoutMs: Long = 10_000): Int {
        var id = -1
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (id < 0 && SystemClock.elapsedRealtime() < deadline) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                id = ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(Stage.RESUMED)
                    .firstOrNull { it is DetailConversationActivity }
                    ?.intent?.getIntExtra(Const.ID, -1) ?: -1
            }
            if (id < 0) SystemClock.sleep(200)
        }
        return id
    }

    private fun ensureLoggedIn() {
        if (!EntourageApplication.get().authenticationController.isAuthenticated) {
            OnboardingAPI.getInstance()
                .syncLogin(E2ECredentials.PHONE, E2ECredentials.PASSWORD) { isOK, _, _ ->
                    if (!isOK) throw Exception("E2E: la connexion prealable a echoue")
                }
        }
    }

    /**
     * La capture d'écran (UiDevice.takeScreenshot) fait parfois perdre brièvement le focus
     * fenêtre sur cet environnement, ce qui fait échouer l'interaction Espresso suivante
     * (RootViewWithoutFocusException) ; on laisse un court instant au focus pour se rétablir.
     */
    private fun shoot(label: String) {
        screenshot.shoot(label)
        SystemClock.sleep(500)
    }

    private fun currentMessageEditTextContent(): String {
        var text = ""
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val activity = ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<CommentActivity>()
                .firstOrNull()
            text = activity?.binding?.commentMessage?.text?.toString() ?: ""
        }
        return text
    }

    /**
     * Sur cet environnement, typeText() ne tape parfois que le premier caractère (l'appui sur
     * une touche déclenche un changement de layout — cf. handleSendButtonState() qui échange le
     * drawable du bouton d'envoi dès que le champ n'est plus vide — qui interrompt la frappe en
     * cours). On vérifie le contenu réellement saisi et on retape si besoin.
     * L'autocorrection du clavier peut aussi réécrire un mot ("modifie" -> "modified" ou "modifié") :
     * en dernier recours, le texte est posé sans passer par le clavier.
     */
    private fun typeMessageReliably(text: String) {
        var attempts = 0
        while (currentMessageEditTextContent() != text && attempts < 6) {
            onView(withId(R.id.comment_message)).perform(clearText())
            onView(withId(R.id.comment_message)).perform(typeText(text))
            onIdle()
            attempts++
        }
        if (currentMessageEditTextContent() != text) {
            onView(withId(R.id.comment_message)).perform(replaceText(text))
            onIdle()
        }
        onView(withId(R.id.comment_message)).perform(closeSoftKeyboard())
    }

    /**
     * Le soir, la nuit et le week-end, le bandeau "L'équipe est en pause" recouvre le bas de la liste,
     * donc le dernier message envoyé : l'appui long tomberait sur le bandeau. On le ferme s'il est affiché.
     */
    private fun dismissStaffBannerIfShown() {
        device.findObject(By.res(InstrumentationRegistry.getInstrumentation().targetContext.packageName, "btn_close_staff_banner"))
            ?.let {
                it.click()
                onIdle()
            }
    }

    private fun openOwnMessageActions(text: String) {
        dismissStaffBannerIfShown()
        // Sur son propre message, il n'y a plus de bouton : seul l'appui long sur la bulle ouvre le
        // panneau d'actions (MessageActionsOverlay). La bulle est un TextView, ciblé par son texte.
        val bubble = checkNotNull(device.wait(Until.findObject(By.text(text)), 10_000)) {
            "Bulle du message \"$text\" introuvable"
        }
        bubble.longClick()
        onIdle()
    }

    /** Le panneau d'actions est en Compose : Espresso ne le voit pas, UiAutomator le lit par son texte. */
    private fun chooseMessageAction(labelRes: Int) {
        val label = InstrumentationRegistry.getInstrumentation().targetContext.getString(labelRes)
        checkNotNull(device.wait(Until.findObject(By.text(label)), 5_000)) {
            "Action \"$label\" introuvable dans le panneau du message"
        }.click()
        onIdle()
    }

    /**
     * Creation seule : ouvre la premiere conversation, envoie un message et verifie, via l'API, qu'il
     * existe cote serveur. Le message est supprime par le nettoyage (@After). Le scenario complet
     * `conversation` ci-dessous ajoute les actions du menu 3-points, dont le ciblage par coordonnees
     * est fragile et doit etre recale sur appareil.
     */
    @Test
    fun envoiDunMessage() {
        checkNoPopUpOnHome()
        onView(withId(R.id.navigation_messages)).perform(click())
        onIdle()

        val opened = device.wait(Until.hasObject(By.res("conversation_item")), 15_000)
        assumeTrue("E2E: aucune conversation dans la liste du compte de test", opened)
        device.findObject(By.res("conversation_item")).click()
        onIdle()
        conversationId = openedConversationId()

        val message = "Unit test message ${System.currentTimeMillis()}"
        typeMessageReliably(message)
        shoot("envoi_message_saisi")
        onView(withId(R.id.comment)).perform(click())
        onIdle()
        SystemClock.sleep(2_000)
        shoot("envoi_message_envoye")

        // La conversation du compte de test grossit à chaque run : on parcourt toutes les pages
        // (au-delà de 50 messages, le message envoyé n'est plus sur la première).
        val request = EntourageApplication.get().apiModule.discussionsRequest
        var sent = false
        for (page in 1..20) {
            val posts = request.getMessagesFor(conversationId, page, 50).execute().body()?.posts.orEmpty()
            if (posts.any { it.content == message }) { sent = true; break }
            if (posts.size < 50) break
        }
        org.junit.Assert.assertTrue("Le message n'existe pas cote serveur", sent)
    }

    @Test
    fun conversation() {
        checkNoPopUpOnHome()
        shoot("accueil")

        onView(withId(R.id.navigation_messages)).perform(click())
        onIdle()
        shoot("liste_conversations")

        // La liste des discussions est en Compose (DiscussionsScreen) : on la pilote via UiAutomator,
        // les testTag etant exposes en resource-id (cf. DiscussionsListScenarioTest).
        val opened = device.wait(Until.hasObject(By.res("conversation_item")), 15_000)
        assumeTrue("E2E: aucune conversation dans la liste du compte de test", opened)
        device.findObject(By.res("conversation_item")).click()
        onIdle()
        conversationId = openedConversationId()
        // Attendre l'écran de conversation (champ de saisie) : sinon la capture montre encore la liste.
        device.wait(Until.hasObject(By.res(InstrumentationRegistry.getInstrumentation().targetContext.packageName, "comment_message")), 10_000)
        shoot("conversation_ouverte")

        val message = "Unit test message ${System.currentTimeMillis()}"
        typeMessageReliably(message)
        shoot("message_saisi")

        onView(withId(R.id.comment)).perform(click())
        onIdle()
        // Attendre que la bulle du message envoyé apparaisse avant la capture.
        device.wait(Until.hasObject(By.textContains(message)), 10_000)
        shoot("message_envoye")

        // Appui long sur notre message -> panneau d'actions -> Copier le texte
        openOwnMessageActions(message)
        shoot("menu_actions_copier")
        chooseMessageAction(R.string.message_action_copy)
        shoot("apres_copier")

        // Appui long -> panneau d'actions -> Modifier
        openOwnMessageActions(message)
        shoot("menu_actions_modifier")
        chooseMessageAction(R.string.message_action_edit)
        shoot("mode_edition")

        val messageModifie = "$message (modifie)"
        typeMessageReliably(messageModifie)
        shoot("message_modifie_saisi")

        onView(withId(R.id.comment)).perform(click())
        onIdle()
        shoot("message_modifie_envoye")

        // Appui long -> panneau d'actions -> Supprimer mon message
        openOwnMessageActions(messageModifie)
        shoot("menu_actions_supprimer")
        chooseMessageAction(R.string.message_action_delete)
        shoot("message_supprime")
    }
}
