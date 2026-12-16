package social.entourage.android.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import social.entourage.android.api.request.UserRequest
import social.entourage.android.api.model.CircleResponse

/** Contrat de `GET users/me/circle` (backend `UserServices::CircleFinder`). */
class CircleJsonTest {

    @Test
    fun circle_parsesThreeCloudsAndCounts() {
        val circle = ApiJson.decode<CircleResponse>(ApiJson.fixture("circle.json")).circle

        assertEquals(listOf(11), circle.close.map { it.id })
        assertEquals("Amina B.", circle.close[0].displayName)
        assertEquals("https://example.com/a.jpg", circle.close[0].avatarUrl)
        assertEquals(listOf(12, 13), circle.events.map { it.id })
        assertNull(circle.events[0].avatarUrl)
        assertNull(circle.events[1].avatarUrl)
        assertTrue(circle.groups.isEmpty())
        assertEquals(3, circle.total)
    }

    @Test
    fun circle_missingKeysFallBackToDefaults() {
        val circle = ApiJson.decode<CircleResponse>("""{"circle":{}}""").circle

        assertTrue(circle.close.isEmpty() && circle.events.isEmpty() && circle.groups.isEmpty())
        assertEquals(0, circle.total)
    }

    @Test
    fun circleRequest_hitsTheCircleEndpoint() {
        val get = UserRequest::class.java.getMethod("getCircle").getAnnotation(retrofit2.http.GET::class.java)
        assertEquals("users/me/circle", get.value)
    }
}
