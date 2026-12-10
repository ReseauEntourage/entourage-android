package social.entourage.android.afterLogin

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import social.entourage.android.grantPermissionsRule
import org.junit.rules.TestRule
import org.junit.Assert
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import social.entourage.android.MockNotificationGenerator

@LargeTest
@RunWith(AndroidJUnit4::class)
class PushNotificationTest : EntourageTestAfterLogin() {

    //TODO find a way to see the notif in the screenshot
    //private val screenshot = E2EScreenshot("push_notification")
    private val isAppStarted = false
    // La notification est postée de façon asynchrone : 1 s ne suffisait pas sur un émulateur chargé
    // (échecs intermittents de J2/J11). La boucle s'arrête dès qu'elle apparaît.
    private val NOTIFICATION_TIMEOUT = 10_000L

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // This rule will grant the POST_NOTIFICATIONS permission before each test in this class
    private var permissionRule: TestRule = grantPermissionsRule(
        Manifest.permission.POST_NOTIFICATIONS
    )

    @get:Rule
    val ruleChain: RuleChain = RuleChain
        .outerRule(permissionRule)

    //private val entourageID = 2300

    private fun checkNotifEnabled(activity: Context) {
        if (!NotificationManagerCompat.from(activity).areNotificationsEnabled()) {
            Assert.fail(
                "Notifications not allowed for this app"
            )
        }
        NotificationManagerCompat.from(activity).cancelAll()
    }

    @Before
    fun customSetUp() {
        checkNotifEnabled(context)
    }

    private fun startIntent(intent: Intent) {
        if (!isAppStarted) {
            context.startActivity(intent)
        } else {
            context.startActivity(intent)
        }
    }

    @Test
    fun testFCMNotifIntent() {
        val id = MockNotificationGenerator.createFCMNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifConversationMessage() {
        val id = MockNotificationGenerator.createConversationNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifContribMessage() {
        val id = MockNotificationGenerator.createContributionNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifOutingMessage() {
        val id = MockNotificationGenerator.createOutingNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifJoinRequestMessage() {
        val id = MockNotificationGenerator.createJoinRequestNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifInvitationMessage() {
        val id = MockNotificationGenerator.createInvitationNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifJoinRequestAcceptedMessage() {
        val id = MockNotificationGenerator.createJoinRequestAcceptedNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifSolicitationMessage() {
        val id = MockNotificationGenerator.createSolicitationNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifNeighborhoodPostMessage() {
        val id = MockNotificationGenerator.createNeighborhoodPostNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifOutingPostMessage() {
        val id = MockNotificationGenerator.createOutingPostNotification(context)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifWelcomeH1Message() {
        val id = MockNotificationGenerator.createWelcomeNotification(context, "h1", 10)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifWelcomeJ2Message() {
        val id = MockNotificationGenerator.createWelcomeNotification(context, "j2", 11)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifWelcomeJ5Message() {
        val id = MockNotificationGenerator.createWelcomeNotification(context, "j5", 12)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifWelcomeJ8Message() {
        val id = MockNotificationGenerator.createWelcomeNotification(context, "j8", 13)
        checkNotifMessage(id)
    }

    @Test
    fun testNotifWelcomeJ11Message() {
        val id = MockNotificationGenerator.createWelcomeNotification(context, "j11", 14)
        checkNotifMessage(id)
    }

    private fun checkNotifMessage(id: Int) {
        val deadline = SystemClock.elapsedRealtime() + NOTIFICATION_TIMEOUT
        var notificationId: Int? = null
        while (true) {
            val notifs = NotificationManagerCompat.from(context).activeNotifications
            val match = notifs.firstOrNull { notification -> notification.id == id }
            if (match != null) {
                notificationId = match.id
                break
            }
            if (SystemClock.elapsedRealtime() > deadline) break
            SystemClock.sleep(20)
        }
        //TODO find a way to see the notif in the screenshot
//        screenshot.shoot("notif_$id")
        Assert.assertNotNull(
            "Notification with id '${id}' not found in shade.",
            notificationId
        )
    }
}
