package social.entourage.android.events.details

import androidx.annotation.StringRes
import social.entourage.android.R
import java.util.Calendar
import java.util.Date

/**
 * Quels blocs la page d'un événement affiche, selon le rôle de l'utilisateur et la date
 * (change improve-event-journey, parcours participant). Logique pure, sans UI, testée à part.
 */
enum class EventViewerRole {
    /** Pas inscrit. */
    VISITOR,

    /** Inscrit, sans être l'organisateur. */
    PARTICIPANT,

    /** Créateur de l'événement. */
    ORGANIZER;

    companion object {
        fun of(isMember: Boolean, isOrganizer: Boolean): EventViewerRole = when {
            isOrganizer -> ORGANIZER
            isMember -> PARTICIPANT
            else -> VISITOR
        }
    }
}

/** Blocs optionnels de la page d'un événement. */
data class EventDetailBlocks(
    /** Bandeau « Première fois ? » et bloc « La garantie conviviale ». */
    val showsWelcomeGuarantee: Boolean = false,
    /** Lien « Contacter l'organisateur » : dans « La garantie conviviale » (visiteur) et dans « Avant l'événement » (inscrit). */
    val showsContactOrganizer: Boolean = false,
    /** Pastille « Écrire » de la ligne « Organisé par ». */
    val showsWriteToOrganizer: Boolean = false,
    /** Encart « Avant l'événement » (change add-participant-before-you-come). */
    val showsBeforeTheEvent: Boolean = false,
    /** Bloc « Bon à savoir » (fiches du participant). */
    val showsGoodToKnow: Boolean = false,
    /** « Se désinscrire » (bandeau) et « Quitter l'événement » : sans objet une fois l'événement passé. */
    val showsLeave: Boolean = true,
)

object EventDetailVisibility {

    /**
     * @param eventEnd fin de l'événement (`metadata.endsAt`) ; à défaut, l'encart reste affiché.
     * @param now instant courant (injecté pour les tests).
     * @param calendarFactory fournit le calendrier (fuseau) utilisé pour « la fin du jour de l'événement ».
     */
    fun blocks(
        role: EventViewerRole,
        eventEnd: Date?,
        now: Date = Date(),
        calendarFactory: () -> Calendar = { Calendar.getInstance() },
    ): EventDetailBlocks {
        val isUpcoming = isBeforeEndOfEventDay(eventEnd, now, calendarFactory)
        return when (role) {
            // Passé : « Bon à savoir » n'a plus lieu d'être et on ne peut plus contacter l'organisateur depuis la garantie
            // (« Écrire » reste). La garantie, elle, rassure toujours sur ce qu'est un événement Entourage.
            EventViewerRole.VISITOR -> EventDetailBlocks(
                showsWelcomeGuarantee = true,
                showsContactOrganizer = isUpcoming,
                showsWriteToOrganizer = true,
                showsBeforeTheEvent = false,
                showsGoodToKnow = isUpcoming,
            )
            // Retour d'Alex (10 décembre) : le lien de contact est dans « Avant l'événement » pour l'inscrit.
            EventViewerRole.PARTICIPANT -> EventDetailBlocks(
                showsWelcomeGuarantee = false,
                showsContactOrganizer = isUpcoming,
                showsWriteToOrganizer = true,
                showsBeforeTheEvent = isUpcoming,
                showsGoodToKnow = isUpcoming,
                showsLeave = isUpcoming,
            )
            // Aucun des blocs du participant : la page de l'organisateur reste celle d'aujourd'hui.
            EventViewerRole.ORGANIZER -> EventDetailBlocks()
        }
    }

    /** Vrai jusqu'à la fin du jour de l'événement (23 h 59 de la date de fin). */
    fun isBeforeEndOfEventDay(
        eventEnd: Date?,
        now: Date,
        calendarFactory: () -> Calendar = { Calendar.getInstance() },
    ): Boolean {
        if (eventEnd == null) return true
        val endOfDay = calendarFactory().apply {
            time = eventEnd
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }.time
        return now.before(endOfDay)
    }
}

/** Libellés accordés au genre de l'utilisateur (valeurs `female`, `male`, `secret`). */
object EventGenderWording {

    /** Titre de l'écran de confirmation après « Participer ». */
    @StringRes
    fun joinedTitleRes(gender: String?): Int = when (gender) {
        "female" -> R.string.event_joined_title_female
        "male" -> R.string.event_joined_title_male
        else -> R.string.event_joined_title
    }
}
