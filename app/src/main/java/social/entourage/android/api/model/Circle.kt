package social.entourage.android.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable as KSerializable

/** A person of the circle returned by `GET users/me/circle`. */
@KSerializable
class CirclePerson(
    val id: Int = 0,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null
)

@KSerializable
class CircleCounts(
    val close: Int = 0,
    val events: Int = 0,
    val groups: Int = 0
)

/**
 * The people within reach of the user, in three clouds:
 * [close] (private conversations), [events] (same events, n+1), [groups] (neighborhood group, n+2).
 * A person only appears in the closest cloud. [counts] are the real totals, the lists may be capped.
 */
@KSerializable
class Circle(
    val close: List<CirclePerson> = emptyList(),
    val events: List<CirclePerson> = emptyList(),
    val groups: List<CirclePerson> = emptyList(),
    val counts: CircleCounts = CircleCounts()
) {
    val total: Int get() = counts.close + counts.events + counts.groups
}

@KSerializable
class CircleResponse(@SerialName("circle") val circle: Circle)
