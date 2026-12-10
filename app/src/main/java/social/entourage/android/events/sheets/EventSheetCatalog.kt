package social.entourage.android.events.sheets

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import social.entourage.android.R

/**
 * Une fiche « Bon à savoir » du participant (change improve-event-journey, spec content-sheets).
 * Le contenu est codé dans l'app, dans un fichier par app : repli sur le français dans toutes les langues.
 * Les valeurs des tuiles viennent des fiches `V2-Fiche-*` de la maquette.
 */
data class EventSheet(
    /** Identifiant stable, utilisé dans le lien profond `/app/event-sheets/<id>`. */
    val id: String,
    @StringRes val titleRes: Int,
    val readMinutes: Int,
    /** Fond de la tuile (ARGB). */
    val tileBackground: Long,
    /** Couleur de l'icône (ARGB). */
    val tileForeground: Long,
    @DrawableRes val iconRes: Int,
)

object EventSheetCatalog {

    const val WELCOME = "welcome"
    const val HOW_IT_WORKS = "how-it-works"
    const val SAFE_SPACE = "safe-space"
    const val GOING_ALONE = "going-alone"
    const val FAQ = "faq"

    /** Fiches du bloc « Bon à savoir » du participant, dans l'ordre d'affichage. */
    val participantSheets: List<EventSheet> = listOf(
        EventSheet(WELCOME, R.string.event_sheet_welcome_title, 2, 0xFFE2F4F4, 0xFF2F8F92, R.drawable.ic_event_sheet_smile),
        EventSheet(HOW_IT_WORKS, R.string.event_sheet_how_title, 1, 0xFFFEEAE3, 0xFFF55F24, R.drawable.ic_event_sheet_calendar),
        EventSheet(SAFE_SPACE, R.string.event_sheet_safe_title, 2, 0xFFFDE7EF, 0xFFD0507E, R.drawable.ic_event_sheet_shield),
        EventSheet(GOING_ALONE, R.string.event_sheet_alone_title, 2, 0xFFFFF3D1, 0xFFC98A00, R.drawable.ic_event_sheet_users),
        // « Questions fréquentes » (FAQ, pastille 0xFFECE9FB / 0xFF6A5ACD, icône ic_event_sheet_help) : listée quand ses
        // textes seront livrés (une seule réponse sur sept est écrite dans la maquette).
    )

    fun sheet(id: String): EventSheet? = participantSheets.firstOrNull { it.id == id }
}
