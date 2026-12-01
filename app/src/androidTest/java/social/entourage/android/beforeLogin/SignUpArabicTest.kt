package social.entourage.android.beforeLogin

import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onIdle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import social.entourage.android.BuildConfig
import social.entourage.android.e2e.E2EScreenshot
import social.entourage.android.language.LanguageManager
import social.entourage.android.onboarding.onboard.OnboardingStartActivity
import timber.log.Timber
import java.util.Locale

/**
 * Inscription avec le téléphone en arabe (langue de l'app et locale par défaut). On utilise le
 * numéro du compte de test, déjà inscrit : si la requête part correctement, le serveur répond
 * « déjà inscrit » (comme en français), sans créer de compte ni envoyer de SMS.
 */
@LargeTest
@RunWith(AndroidJUnit4::class)
class SignUpArabicTest : EntourageTestBeforeLogin() {

    private val screenshot = E2EScreenshot("sign_up_arabe")
    private var previousLocale: Locale = Locale.getDefault()
    private var scenario: ActivityScenario<OnboardingStartActivity>? = null

    @Before
    fun switchToArabic() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        previousLocale = Locale.getDefault()
        Locale.setDefault(Locale("ar"))
        LanguageManager.saveLanguageToPreferences(context, "ar")
        scenario = ActivityScenario.launch(OnboardingStartActivity::class.java)
        scenario?.onActivity { activity -> super.setUp(activity) }
    }

    @After
    fun restoreLanguage() {
        scenario?.close()
        Locale.setDefault(previousLocale)
        LanguageManager.saveLanguageToPreferences(ApplicationProvider.getApplicationContext(), "fr")
    }

    @Test
    fun alreadyUsedPhoneNumberWithLatinDigits() {
        signUpRobot {
            fillNames()
            typePhoneNumber(BuildConfig.TEST_ACCOUNT_LOGIN)
            screenshot.shoot("telephone_chiffres_latins")
            clickNext()
        }
        onIdle()
        Thread.sleep(3_000)
        screenshot.shoot("apres_suivant_chiffres_latins")
        Timber.tag("E2E-AR").i("latin digits flow finished")
        signUpRobot {} verify { isAlreadyRegisteredErrorDisplayed() }
    }

    @Test
    fun alreadyUsedPhoneNumberWithArabicDigits() {
        // Un clavier arabe saisit les chiffres arabes-indiens (٠١٢٣٤٥٦٧٨٩).
        val arabicDigits = BuildConfig.TEST_ACCOUNT_LOGIN.map { c ->
            if (c in '0'..'9') ('٠' + (c - '0')) else c
        }.joinToString("")
        signUpRobot {
            fillNames()
            typePhoneNumber(arabicDigits)
            screenshot.shoot("telephone_chiffres_arabes")
            clickNext()
        }
        onIdle()
        Thread.sleep(3_000)
        screenshot.shoot("apres_suivant_chiffres_arabes")
        Timber.tag("E2E-AR").i("arabic digits flow finished")
        signUpRobot {} verify { isAlreadyRegisteredErrorDisplayed() }
    }
}
