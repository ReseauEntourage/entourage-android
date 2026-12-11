package social.entourage.android.suggestion

import androidx.compose.runtime.Composable

/**
 * Ce que l'écran d'accueil Compose lit du moteur de suggestions : la zone « Votre prochain pas » (hero) et la zone
 * des autres pistes (explorer), chacune visible ou non, et leur rendu. [HomeSuggestionSection] est l'implémentation
 * réelle ; les tests d'écran en fournissent une factice, sans fragment ni réseau.
 */
interface HomeSuggestionSlots {
    val heroVisibleInCompose: Boolean
    val explorerVisibleInCompose: Boolean

    @Composable
    fun HeroItem()

    @Composable
    fun ExplorerItem()
}
