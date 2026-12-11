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

    /** Questions et réponses repliables (la première est ouverte au départ). */
    data class Faq(val items: List<Pair<String, String>>) : EventSheetBlock()

    /** Encadré beige : titre et questions en liens, qui ouvrent la fiche [sheetId]. */
    data class FaqLinks(val title: String, val questions: List<String>, val sheetId: String) : EventSheetBlock()

    /** Encadré beige avec une bulle : titre et texte. */
    data class Callout(val title: String, val text: String) : EventSheetBlock()
}

/** Photo de tête d'une fiche : la ressource et sa description pour TalkBack. */
data class EventSheetHeroImage(
    @DrawableRes val image: Int,
    val description: String,
)

data class EventSheetContent(
    val title: String,
    val subtitle: String?,
    /** Photo de tête (180 dp, coins arrondis) ; null : pas de photo (la fiche « Questions fréquentes » n'en a pas). */
    val heroImage: EventSheetHeroImage?,
    val blocks: List<EventSheetBlock>,
    /** Pied de page : « Écrire à l'équipe Entourage » (conversation privée avec le contact Entourage de la personne). */
    val showsTeamContact: Boolean = false,
)

object EventSheetContentCatalog {

    fun content(sheetId: String): EventSheetContent? = when (sheetId) {
        EventSheetCatalog.WELCOME -> welcome
        EventSheetCatalog.HOW_IT_WORKS -> howItWorks
        EventSheetCatalog.SAFE_SPACE -> safeSpace
        EventSheetCatalog.GOING_ALONE -> goingAlone
        EventSheetCatalog.FAQ -> faq
        else -> null
    }

    private val welcome = EventSheetContent(
        title = "Vous êtes bienvenu·e",
        subtitle = "Peut-être que vous vous posez des questions.",
        heroImage = EventSheetHeroImage(R.drawable.event_sheet_welcome, "Un groupe joue au basket et rit, les bras levés"),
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

    private val howItWorks = EventSheetContent(
        title = "Comment ça se passe, un événement Entourage ?",
        subtitle = null,
        heroImage = EventSheetHeroImage(R.drawable.event_sheet_how_it_works, "Des participants partagent un petit-déjeuner autour d'une table"),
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
            EventSheetBlock.FaqLinks(
                "Questions fréquentes",
                listOf("C'est gratuit ?", "Et si je ne parle pas bien français ?"),
                EventSheetCatalog.FAQ,
            ),
        ),
    )

    private val safeSpace = EventSheetContent(
        title = "Un espace bienveillant et sécurisé",
        subtitle = "Les événements Entourage sont des espaces de rencontre fondés sur le respect mutuel. Tout le monde y est accueilli avec bienveillance, quelle que soit sa situation, son origine, sa façon de parler ou de se présenter.",
        heroImage = EventSheetHeroImage(R.drawable.event_sheet_safe_space, "Un groupe se fait un câlin collectif au bord d'un canal"),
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
        showsTeamContact = true,
    )

    private val goingAlone = EventSheetContent(
        title = "Et si j'y vais seul·e ?",
        subtitle = "Vous n'avez pas forcément quelqu'un à emmener avec vous. C'est tout à fait normal, et c'est tout à fait bien.",
        heroImage = EventSheetHeroImage(R.drawable.event_sheet_going_alone, "Des voisins discutent assis sur des bancs dans la rue"),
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

    /** Textes fournis par le PM (page de questions du 10 décembre 2026), en vouvoiement. */
    private val faq = EventSheetContent(
        title = "Vos questions avant l'événement",
        subtitle = null,
        heroImage = null,
        blocks = listOf(
            EventSheetBlock.Faq(
                listOf(
                    "C'est gratuit ?" to "Oui, les événements Entourage sont gratuits.",
                    "Est-ce qu'il faut apporter quelque chose ?" to "Ce n'est pas obligatoire. Si l'organisateur a prévu quelque chose de particulier, il le précisera dans la description de l'événement. En cas de doute, vous pouvez lui poser la question directement depuis l'application.",
                    "Est-ce qu'il y a à manger ou à boire ?" to "Ça dépend des événements. Certains sont autour d'un repas partagé, d'autres autour d'un café ou d'une activité. Consultez la description de l'événement pour le savoir.",
                    "Et si je ne parle pas bien français ?" to "Vous êtes le bienvenu·e. Les échanges se font naturellement, sans pression. On trouve toujours un moyen de se comprendre.",
                    "Est-ce que je peux venir avec mes enfants ?" to "Cela dépend de l'événement. Vérifiez la description ou posez la question à l'organisateur ou l'organisatrice depuis l'application.",
                    "Et si j'ai un empêchement de dernière minute ?" to "Pas de souci. Pensez simplement à annuler votre inscription depuis l'application pour que l'organisateur puisse s'organiser.",
                    "Je n'ai pas de smartphone ou je ne suis pas très à l'aise avec l'application." to "Vous pouvez contacter l'équipe Entourage, elle est là pour vous aider.",
                )
            ),
            EventSheetBlock.Callout(
                "Une autre question ?",
                "Posez-la à l'organisateur ou l'organisatrice depuis la page de l'événement, ou écrivez à l'équipe Entourage."
            ),
        ),
        showsTeamContact = true,
    )
}
