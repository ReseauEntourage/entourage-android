package social.entourage.android.events.details

/** Initiales de l'organisateur (« Prénom N. » → « PN »), affichées sur un disque de couleur quand il n'a pas de photo. */
object EventHostInitials {

    fun of(hostName: String?): String =
        hostName.orEmpty()
            .split(' ', '-', '\'', '’')
            .mapNotNull { part -> part.firstOrNull { it.isLetter() } }
            .take(2)
            .joinToString("")
            .uppercase()
}
