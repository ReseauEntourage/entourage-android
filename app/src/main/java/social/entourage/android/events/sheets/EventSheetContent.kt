package social.entourage.android.events.sheets

import androidx.annotation.DrawableRes
import social.entourage.android.R

/**
 * Contenu des fiches « Bon à savoir » du participant (change improve-event-journey).
 * Le contenu est codé ici, en français seul, pas dans `strings.xml` : une fiche est une donnée et le repli sur
 * le français vaut pour toutes les langues. Textes repris des écrans `V2-Fiche-*` de la maquette, en vouvoiement.
 */
sealed class EventSheetBlock {
    /** Questions en orange avec un trait à gauche. */
    data class Questions(val questions: List<String>) : EventSheetBlock()

    data class Paragraph(val text: String) : EventSheetBlock()

    /** Tuile d'icône, titre et texte. */
    data class Section(@DrawableRes val icon: Int, val title: String, val text: String) : EventSheetBlock()

    /** Encart orange : mot-clé en gras puis la suite. */
    data class Banner(val bold: String, val text: String) : EventSheetBlock()

    /** Repères cochés : mot-clé en gras puis la suite. */
    data class Tips(val title: String, val items: List<Pair<String, String>>) : EventSheetBlock()

    /** Encadré beige avec un cœur. */
    data class Highlight(val title: String, val text: String) : EventSheetBlock()
}

data class EventSheetContent(
    val title: String,
    val subtitle: String?,
    /** Icônes des trois disques de l'illustration (orange, jaune, bleu). */
    @DrawableRes val heroIcons: List<Int>,
    val blocks: List<EventSheetBlock>,
)

object EventSheetContentCatalog {

    fun content(sheetId: String): EventSheetContent? = when (sheetId) {
        EventSheetCatalog.WELCOME -> welcome
        EventSheetCatalog.HOW_IT_WORKS -> howItWorks
        EventSheetCatalog.SAFE_SPACE -> safeSpace
        EventSheetCatalog.GOING_ALONE -> goingAlone
        else -> null
    }

    private val welcome = EventSheetContent(
        title = "Vous êtes bienvenu·e",
        subtitle = "Peut-être que vous vous posez des questions.",
        heroIcons = listOf(R.drawable.ic_event_heart, R.drawable.ic_event_sheet_smile, R.drawable.ic_event_star),
        blocks = listOf(
            EventSheetBlock.Questions(
                listOf(
                    "Est-ce que je vais avoir des choses à dire ?",
                    "Est-ce que je vais me sentir à ma place ?",
                    "Est-ce que les autres ne vont pas me juger ?",
                )
            ),
            EventSheetBlock.Paragraph(
                "Ces questions sont normales. Elles traversent l'esprit de beaucoup de personnes avant d'arriver, y compris celles qui viennent depuis longtemps."
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_sheet_users, "Il n'y a pas de profil idéal",
                "Ces événements rassemblent des personnes de toutes situations, de tous horizons, avec des parcours très différents. C'est ce mélange qui crée des rencontres qu'on ne fait nulle part ailleurs."
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_eye, "Pas de bonne façon d'être",
                "Pas de bonne façon de parler. Vous avez le droit de rester silencieux·se, d'écouter, d'observer. Et quand même de repartir avec quelque chose."
            ),
            EventSheetBlock.Banner(
                "Venez comme vous êtes.",
                " Le simple fait d'être ensemble (partager un moment, un espace, un café), ça compte. C'est tout ce qu'on vous demande."
            ),
        ),
    )

    // La fin de la maquette (« Questions fréquentes » : C'est gratuit ? / Et si je ne parle pas bien français ?)
    // renvoie à la fiche FAQ, dont les textes ne sont pas encore livrés : le bloc est ajouté avec elle.
    private val howItWorks = EventSheetContent(
        title = "Comment ça se passe, un événement Entourage ?",
        subtitle = null,
        heroIcons = listOf(R.drawable.ic_event_coffee, R.drawable.ic_event_sheet_users, R.drawable.ic_event_heart),
        blocks = listOf(
            EventSheetBlock.Banner(
                "Tout le monde est le bienvenu.",
                " C'est un temps convivial de rencontre : il n'y a pas de pression, chacun participe comme il le sent."
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_sheet_users, "Qui organise",
                "Un habitant du quartier, une association ou l'équipe Entourage. L'organisateur est présent du début à la fin."
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_coffee, "Ce qui se passe",
                "Il y a toujours une activité (un jeu, un atelier, un repas), mais rien d'obligatoire. Vous pouvez participer, ou simplement discuter à côté."
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_heart, "Qui est là",
                "Des voisins, des habitués, des curieux, des personnes de tous horizons. C'est ce mélange qui rend ces moments uniques."
            ),
        ),
    )

    // Le bouton « Écrire à l'équipe Entourage » de la maquette n'est pas repris : aucune destination définie.
    private val safeSpace = EventSheetContent(
        title = "Un espace bienveillant et sécurisé",
        subtitle = "Les événements Entourage sont des espaces de rencontre fondés sur le respect mutuel. Tout le monde y est accueilli avec bienveillance, quelle que soit sa situation, son origine, sa façon de parler ou de se présenter.",
        heroIcons = listOf(R.drawable.ic_event_sheet_shield, R.drawable.ic_event_heart, R.drawable.ic_event_sheet_users),
        blocks = listOf(
            EventSheetBlock.Section(
                R.drawable.ic_event_sheet_smile, "Un organisateur présent",
                "L'organisateur ou l'organisatrice est là tout au long du moment. Si quelque chose vous met mal à l'aise, vous pouvez vous adresser à lui ou à elle directement et en toute confiance. Vous n'avez pas à gérer ça seul·e."
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_door, "Vous pouvez partir à tout moment",
                "Si vous ne vous sentez pas bien, vous êtes libre de partir. Sans vous justifier, sans prévenir. Votre confort passe avant tout."
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_sheet_help, "L'équipe Entourage est joignable",
                "Pour signaler quelque chose après l'événement, ou si vous avez besoin d'un soutien, contactez l'équipe Entourage depuis l'application. Vos retours nous aident à garder ces espaces des lieux où tout le monde se sent bien."
            ),
        ),
    )

    private val goingAlone = EventSheetContent(
        title = "Et si j'y vais seul·e ?",
        subtitle = "Vous n'avez pas forcément quelqu'un à emmener avec vous. C'est tout à fait normal, et c'est tout à fait bien.",
        heroIcons = listOf(R.drawable.ic_event_sheet_users, R.drawable.ic_event_coffee, R.drawable.ic_event_heart),
        blocks = listOf(
            EventSheetBlock.Paragraph(
                "Un événement Entourage est justement fait pour ça : venir comme on est, et repartir avec un peu plus que ce qu'on avait en arrivant. Une conversation inattendue, un prénom qu'on n'oublie pas, une rencontre avec quelqu'un dont le parcours est très différent du sien."
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_sheet_smile, "Si vous venez seul·e",
                "Vous ne serez pas livré·e à vous-même. L'organisateur ou l'organisatrice est toujours présent·e : dites-lui que c'est votre première fois. Ça suffit souvent à lancer le moment."
            ),
            EventSheetBlock.Tips(
                "Quelques repères si vous êtes timide",
                listOf(
                    "Arriver à l'heure" to " : c'est le moment où tout le monde se retrouve, les présentations se font naturellement.",
                    "Se donner une petite tâche" to " pour se sentir à sa place : prendre un café, aider à installer des chaises.",
                    "Chercher quelqu'un qui a l'air de chercher aussi" to " : vous avez déjà quelque chose en commun.",
                )
            ),
            EventSheetBlock.Section(
                R.drawable.ic_event_sheet_users, "Si vous voulez venir accompagné·e",
                "Des proches, des voisins, des collègues à qui ça pourrait plaire ? Proposez-leur. Venir à deux ou en petit groupe, c'est aussi une belle façon de partager quelque chose de différent."
            ),
            EventSheetBlock.Highlight("Il y a de la place pour tout le monde", "Dans tous les cas, l'événement est ouvert."),
        ),
    )
}
