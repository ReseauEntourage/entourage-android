package social.entourage.android.home

import social.entourage.android.api.model.Pedago

/** Nombre maximal de contenus de la section « Contenus à découvrir » de l'accueil (EN-9940). */
const val HOME_PEDAGO_MAX = 3

/**
 * Contenus de la section « Contenus à découvrir » : les [HOME_PEDAGO_MAX] premiers contenus non lus de la liste
 * complète, dans son ordre. Moins s'il y en a moins, aucun si tout est lu (la section est alors masquée, avec son
 * titre et son « Voir tout »). Un contenu dont l'état de lecture est inconnu (`watched == null`) n'est pas proposé.
 */
fun homePedagosToDiscover(all: List<Pedago>): List<Pedago> =
    all.filter { it.watched == false }.take(HOME_PEDAGO_MAX)
