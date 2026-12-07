package social.entourage.android.enhanced_onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

/** Priorité de l'écran de fin d'onboarding (EN-9896) : outings > both_actions > resources > neighborhoods. */
class OnboardingEndScreenTest {

    private fun resolve(vararg involvements: String, asking: Boolean = false, haveEvent: Boolean = true) =
        resolveOnboardingEndScreen(involvements.toList(), asking, haveEvent)

    @Test fun outingsAndBothActionsShowOutings() =
        assertEquals(OnboardingEndScreen.OUTINGS_WITH_EVENTS, resolve("both_actions", "outings"))

    @Test fun bothActionsAloneShowsBothActions() =
        assertEquals(OnboardingEndScreen.BOTH_ACTIONS, resolve("both_actions"))

    @Test fun outingsAloneShowsOutings() =
        assertEquals(OnboardingEndScreen.OUTINGS_WITH_EVENTS, resolve("outings"))

    @Test fun outingsBothActionsAndResourcesShowOutings() =
        assertEquals(OnboardingEndScreen.OUTINGS_WITH_EVENTS, resolve("resources", "both_actions", "outings"))

    @Test fun bothActionsAndResourcesShowBothActions() =
        assertEquals(OnboardingEndScreen.BOTH_ACTIONS, resolve("resources", "both_actions"))

    @Test fun resourcesAloneShowsResources() =
        assertEquals(OnboardingEndScreen.RESOURCES, resolve("resources"))

    @Test fun neighborhoodsAloneShowsNeighborhoods() =
        assertEquals(OnboardingEndScreen.NEIGHBORHOODS, resolve("neighborhoods"))

    @Test fun resourcesBeforeNeighborhoods() =
        assertEquals(OnboardingEndScreen.RESOURCES, resolve("neighborhoods", "resources"))

    @Test fun outingsWithoutEventShowsNoEventEvenWithBothActions() {
        val screen = resolve("both_actions", "outings", haveEvent = false)
        assertEquals(OnboardingEndScreen.OUTINGS_WITHOUT_EVENTS, screen)
        assertEquals("no_event", screen.category)
    }

    @Test fun askingProfileWithOutingsShowsOutings() {
        assertEquals(OnboardingEndScreen.OUTINGS_WITH_EVENTS, resolve("both_actions", "outings", asking = true))
        assertEquals(OnboardingEndScreen.OUTINGS_WITH_EVENTS, resolve("outings", asking = true))
        assertEquals(
            OnboardingEndScreen.OUTINGS_WITHOUT_EVENTS,
            resolve("both_actions", "outings", asking = true, haveEvent = false),
        )
    }

    @Test fun askingProfileWithoutOutingsFollowsTheNormalOrder() {
        assertEquals(OnboardingEndScreen.ASK_HELP, resolve("both_actions", asking = true))
        assertEquals(OnboardingEndScreen.ASK_HELP, resolve("resources", "both_actions", asking = true))
        assertEquals(OnboardingEndScreen.RESOURCES, resolve("resources", asking = true))
        assertEquals(OnboardingEndScreen.RESOURCES, resolve("neighborhoods", "resources", asking = true))
        assertEquals(OnboardingEndScreen.NEIGHBORHOODS, resolve("neighborhoods", asking = true))
        assertEquals(OnboardingEndScreen.DEFAULT, resolve(asking = true))
    }

    @Test fun emptyInvolvementsShowDefaultEventScreen() {
        val screen = resolve()
        assertEquals(OnboardingEndScreen.DEFAULT, screen)
        assertEquals("event", screen.category)
    }

    @Test fun unknownInvolvementKeepsLegacyCategory() {
        val screen = resolve("solicitations")
        assertEquals(OnboardingEndScreen.UNKNOWN, screen)
        assertEquals("both_actions", screen.category)
    }

    @Test fun categoriesMatchNavigationKeys() {
        assertEquals("event", OnboardingEndScreen.OUTINGS_WITH_EVENTS.category)
        assertEquals("both_actions", OnboardingEndScreen.BOTH_ACTIONS.category)
        assertEquals("resources", OnboardingEndScreen.RESOURCES.category)
        assertEquals("neighborhoods", OnboardingEndScreen.NEIGHBORHOODS.category)
    }

    @Test fun askingProfileIsContributionPreferenceOrIsolatedGoal() {
        assertEquals(true, isAskingProfile("contribution", isUserTypeAlone = false))
        assertEquals(true, isAskingProfile(null, isUserTypeAlone = true))
        assertEquals(true, isAskingProfile("contribution", isUserTypeAlone = true))
        assertEquals(false, isAskingProfile("help", isUserTypeAlone = false))
        assertEquals(false, isAskingProfile(null, isUserTypeAlone = false))
    }
}
