package social.entourage.android

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.autofill.AutofillManager
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.IdlingRegistry
import androidx.test.espresso.IdlingResource
import androidx.test.espresso.Root
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.hamcrest.Matcher
import org.hamcrest.TypeSafeMatcher
import org.junit.ClassRule
import org.junit.Rule
import org.junit.rules.TestWatcher
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

open class EntourageTestWithAPI {
    private var afM: AutofillManager? = null
    protected var resource: IdlingResource? = null
    private val shouldTakeSnapshot = false
    private var isNetworkDisabled = false
    private var isSetUp = false

    @get:Rule(order = Int.MIN_VALUE)
    val failFastRule = FailFastRule()

    @get:Rule
    val screenshotWatcher = object : TestWatcher() {
        override fun failed(e: Throwable?, description: org.junit.runner.Description?) {
            if(shouldTakeSnapshot) {
                myTakeSnapshot(description?.className ?: "Unknown")
            }
        }
    }

    protected fun myTakeSnapshot(className: String = "entourage") {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        val timestamp = sdf.format(Date())
        val fileName = "${timestamp}_${className}.png"
        val storageDir = File("/sdcard/Download/entourage_snapshots")

        try {
            if (!storageDir.exists()) {
                storageDir.mkdirs()
            }
            val file = File(storageDir, fileName)
            val instrumentation = InstrumentationRegistry.getInstrumentation()

            if (UiDevice.getInstance(instrumentation).takeScreenshot(file)) {
                Timber.tag("EntourageTest").i("Snapshot: adb pull ${file.absolutePath}")
            } else {
                Timber.tag("EntourageTest").e("Failed to take screenshot")
            }
        } catch (e: Exception) {
            Timber.tag("EntourageTest").e(e, "Error taking screenshot")
        }
    }

    open fun setUp(activity: Context) {
        if (BuildConfig.BUILD_TYPE == "release") {
            throw IllegalStateException("API tests should not be run on the production flavor!")
        }

        disableAnimationsOnce()

        afM = activity.getSystemService(AutofillManager::class.java)
        afM?.disableAutofillServices()
        if (SHOULD_DISABLE_GOOGLE_PWD_MGR && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) { // Autofill settings are relevant
            try {
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                instrumentation.uiAutomation.executeShellCommand("settings put secure autofill_service null")
            } catch (e: Exception) {
                Timber.e("TestSetup", "Failed to disable autofill_service via UiAutomation", e)
            }
        }

        val client = EntourageApplication[activity].apiModule.okHttpClient
        resource = OkHttpIdlingResource.create("OkHttp", client)
        IdlingRegistry.getInstance().register(resource)

        isSetUp = true
        enableWifiAndData(true)
    }

    open fun tearDown() {
        // Ne défait que ce que setUp() a fait : un test qui ne l'appelle pas ne doit pas toucher aux réglages de l'appareil
        if (isSetUp) {
            isSetUp = false
            IdlingRegistry.getInstance().unregister(resource)
            if (SHOULD_DISABLE_GOOGLE_PWD_MGR && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) { // Autofill settings are relevant
                try {
                    val instrumentation = InstrumentationRegistry.getInstrumentation()
                    instrumentation.uiAutomation.executeShellCommand("settings put secure autofill_service com.google.android.gms/com.google.android.gms.autofill.service.AutofillService")
                } catch (e: Exception) {
                    Timber.e("TestSetup", "Failed to enable autofill_service via UiAutomation", e)
                }
            }
        }
        enableWifiAndData(true)
    }

    protected fun enableWifiAndData(enable: Boolean) {
        if (enable && !isNetworkDisabled) return
        val parameter = if (enable) "enable" else "disable"
        InstrumentationRegistry.getInstrumentation().uiAutomation.apply {
            if(SHOULD_SET_WIFI_STATE) {
                executeShellCommand("svc wifi $parameter")
            }
            executeShellCommand("svc data $parameter")
        }
        isNetworkDisabled = !enable
        Thread.sleep(2000) // Wait for network to stabilize when toggled
    }

    private fun disableAnimationsOnce() {
        if (animationsDisabled) return
        try {
            val uiAutomation = InstrumentationRegistry.getInstrumentation().uiAutomation
            uiAutomation.executeShellCommand("settings put global window_animation_scale 0")
            uiAutomation.executeShellCommand("settings put global transition_animation_scale 0")
            uiAutomation.executeShellCommand("settings put global animator_duration_scale 0")
            animationsDisabled = true
            Timber.tag("EntourageTest").d("Animations disabled for test suite")
        } catch (e: Exception) {
            Timber.tag("EntourageTest").e(e, "Failed to disable animations")
        }
    }

    protected fun closeAutofill(activity: Context?) {
        if (afM == null) {
            afM = activity?.getSystemService(AutofillManager::class.java)
        }
        afM?.cancel()
        afM?.commit()

        // Attempt to dismiss password suggestion dialog using UI Automator (less reliable)
        /*try {
            val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            val dismissButton = device.findObject(UiSelector().clickable(true).instance(0)) // Adjust selector as needed
            if (dismissButton.exists()) {
                dismissButton.click()
            }
        } catch (e: Exception) {
            Timber.d(e)
        }*/
    }

    /**
     * Polls until the view [resId] is displayed, or rethrows the last Espresso failure after
     * [timeoutMs]. Covers work the OkHttp idling resource can't see (calls not enqueued yet,
     * other HTTP clients, delayed fragment transactions).
     */
    /**
     * @param root pass e.g. [androidx.test.espresso.matcher.RootMatchers.isDialog] for a view hosted in its
     * own window (bottom sheet, dialog): the default root matcher may otherwise pick the activity window,
     * which has no focus while the sheet is shown (RootViewWithoutFocusException).
     */
    protected fun waitForView(resId: Int, timeoutMs: Long = 10_000, root: Matcher<Root>? = null) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            try {
                val interaction = onView(withId(resId))
                (root?.let { interaction.inRoot(it) } ?: interaction).check(matches(isDisplayed()))
                return
            } catch (e: Throwable) {
                if (SystemClock.elapsedRealtime() > deadline) throw e
                SystemClock.sleep(50)
            }
        }
    }

    protected fun childAtPosition(
        parentMatcher: Matcher<View>, position: Int
    ): Matcher<View> {

        return object : TypeSafeMatcher<View>() {
            override fun describeTo(description: org.hamcrest.Description) {
                description.appendText("Child at position $position in parent ")
                parentMatcher.describeTo(description)
            }

            public override fun matchesSafely(view: View): Boolean {
                val parent = view.parent
                return parent is ViewGroup && parentMatcher.matches(parent)
                        && view == parent.getChildAt(position)
            }
        }
    }

    companion object {
        const val SHOULD_SET_WIFI_STATE = true
        const val SHOULD_DISABLE_GOOGLE_PWD_MGR = true
        private var animationsDisabled = false

        @JvmField
        @field:ClassRule(order = Int.MIN_VALUE)
        val failFastClassRule = FailFastRule()
    }
}
