package social.entourage.android.enhanced_onboarding

/** Écran de fin d'onboarding ; `category` est la valeur transmise à `OnboardingViewModel.registerAndQuit`. */
enum class OnboardingEndScreen(val category: String) {
    ASK_HELP("ask_help"),
    DEFAULT("event"),
    OUTINGS_WITH_EVENTS("event"),
    OUTINGS_WITHOUT_EVENTS("no_event"),
    BOTH_ACTIONS("both_actions"),
    RESOURCES("resources"),
    NEIGHBORHOODS("neighborhoods"),
    /** Aucun involvement connu : contenu par défaut du layout, catégorie historique `both_actions`. */
    UNKNOWN("both_actions"),
}

/**
 * Priorité : `outings` (tous profils, précaire compris) > profil qui sollicite (précaire) > liste vide
 * > `both_actions` > `resources` > `neighborhoods`.
 */
fun resolveOnboardingEndScreen(
    involvements: List<String>,
    isAskingProfile: Boolean,
    haveEvent: Boolean,
): OnboardingEndScreen = when {
    involvements.contains("outings") ->
        if (haveEvent) OnboardingEndScreen.OUTINGS_WITH_EVENTS else OnboardingEndScreen.OUTINGS_WITHOUT_EVENTS
    isAskingProfile -> OnboardingEndScreen.ASK_HELP
    involvements.isEmpty() -> OnboardingEndScreen.DEFAULT
    involvements.contains("both_actions") -> OnboardingEndScreen.BOTH_ACTIONS
    involvements.contains("resources") -> OnboardingEndScreen.RESOURCES
    involvements.contains("neighborhoods") -> OnboardingEndScreen.NEIGHBORHOODS
    else -> OnboardingEndScreen.UNKNOWN
}

/** Profil « précaire » : signal A (`preference == "contribution"`) ou signal B (objectif personne isolée). */
fun isAskingProfile(preference: String?, isUserTypeAlone: Boolean): Boolean =
    preference == "contribution" || isUserTypeAlone
