package social.entourage.android.api.request

import androidx.collection.ArrayMap
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.http.*
import social.entourage.android.events.create.CreateEvent
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Image
import social.entourage.android.api.model.CompleteReactionsResponse
import social.entourage.android.api.model.ReactionWrapper
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable as KSerializable

@KSerializable
class EventsImagesResponse(@SerialName("entourage_images") val eventImages: ArrayList<Image> = ArrayList())
@KSerializable
class EventsListWrapper(@SerialName("outings") val allEvents: MutableList<Events> = mutableListOf())

@KSerializable
class CreateEventWrapper(@SerialName("outing") val event: CreateEvent)
@KSerializable
class EventWrapper(@SerialName("outing") val event: Events)
@KSerializable
class EventWeekAverageResponse(@SerialName("average") val average: Float = 0f)

interface EventsRequest {
    @POST("outings/{id}/users/unsubscribed_participants")
    fun updateUnsubscribedParticipants(
        @Path("id") eventId: Int,
        @Query("offer_help") offerHelp: Int,
        @Query("ask_for_help") askForHelp: Int,
        @Query("female") female: Int
    ): Call<EventWrapper>
    @GET("outings/week_average")
    fun getEventsWeekAverage(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("travel_distance") travelDistance: Int
    ): Call<EventWeekAverageResponse>

    @GET("entourage_images")
    fun getEventsImages(): Call<EventsImagesResponse>

    /** Événements auxquels l'utilisateur connecté est inscrit (statut accepté), du début de la journée à venir. */
    @GET("users/me/outings")
    fun getMyUpcomingEvents(
        @Query("page") page: Int,
        @Query("per") per: Int,
    ): Call<EventsListWrapper>

    @GET("users/{user_id}/outings")
    fun getMyEvents(
        @Path("user_id") userId: Int,
        @Query("page") page: Int,
        @Query("per") per: Int,
        @Query("travel_distance") travelDistance: Int?,
        @Query("latitude") latitude: Double?,
        @Query("longitude") longitude: Double?,
    ): Call<EventsListWrapper>
    @GET("users/{user_id}/outings")
    fun getMyEventsWithFilter(
        @Path("user_id") userId: Int,
        @Query("page") page: Int,
        @Query("per") per: Int,
        @Query("interest_list") interests: String,
        @Query("travel_distance") travelDistance: Int?,
        @Query("latitude") latitude: Double?,
        @Query("longitude") longitude: Double?,
        @Query("period") period: String,
        @Query("reserved_female") reservedFemale: Boolean? = null,
        @Query("format") format: String? = null,
        @Query("entourage_only") entourageOnly: Boolean? = null
    ): Call<EventsListWrapper>
    @GET("outings")
    fun getAllEvents(
        @Query("page") page: Int,
        @Query("per") per: Int,
        @Query("travel_distance") travelDistance: Int?,
        @Query("latitude") latitude: Double?,
        @Query("longitude") longitude: Double?,
        @Query("period") period:String
    ): Call<EventsListWrapper>
    @GET("outings")
    fun getAllEventsWithFilter(
        @Query("page") page: Int,
        @Query("per") per: Int,
        @Query("interest_list") interests: String,
        @Query("travel_distance") travelDistance: Int?,
        @Query("latitude") latitude: Double?,
        @Query("longitude") longitude: Double?,
        @Query("period") period:String,
        @Query("reserved_female") reservedFemale: Boolean? = null,
        @Query("format") format: String? = null,
        @Query("entourage_only") entourageOnly: Boolean? = null
    ): Call<EventsListWrapper>

    @POST("outings")
    fun createEvent(@Body event: CreateEventWrapper): Call<EventWrapper>

    @POST("outings/{event_id}/report")
    fun reportEvent(
        @Path("event_id") eventId: Int,
        @Body reportWrapper: ReportWrapper
    ): Call<ResponseBody>

    @POST("outings/{event_id}/chat_messages/{post_id}/report")
    fun reportEventPost(
        @Path("event_id") groupId: Int,
        @Path("post_id") postId: Int,
        @Body reportWrapper: ReportWrapper
    ): Call<ResponseBody>

    @DELETE("outings/{event_id}/chat_messages/{post_id}")
    fun deleteEventPost(
        @Path("event_id") groupId: Int,
        @Path("post_id") postId: Int
    ): Call<ResponseBody>

    // Même ressource chat_message que conversations/{id}/chat_messages/{id} (cf.
    // DiscussionsRequest.updateMessage) : à confirmer en recette avant release, ce PATCH
    // n'ayant pas été testé contre le back pour les posts/commentaires de sortie.
    @PATCH("outings/{event_id}/chat_messages/{post_id}")
    fun updatePost(
        @Path("event_id") eventId: Int,
        @Path("post_id") postId: Int,
        @Body params: ArrayMap<String, Any>
    ): Call<PostWrapper>
    @GET("outings/{event_id}/users")
    fun getMembersSearch(
        @Path("event_id") eventId: Int,
        @Query("query") searchQuery: String
    ): Call<MembersWrapper>


    @DELETE("outings/{event_id}/chat_messages/{post_id}/reactions")
    fun deleteReactionAnEventPost(
        @Path("event_id") groupId: Int,
        @Path("post_id") postId: Int
    ): Call<ResponseBody>



    @GET("outings/{id}")
    fun getEvent(@Path("id") eventId: String): Call<EventWrapper>

    @GET("outings/smalltalk")
    fun getEventSmallTalk(): Call<EventWrapper>

    @GET("outings/sensibilisation")
    fun getEventSensibilisation(): Call<EventWrapper>


    @GET("outings/firsts_steps")
    fun getEventListWelcome(): Call<EventsListWrapper>

    @GET("outings/papotages")
    fun getEventsPapotages(): Call<EventsListWrapper>

    @GET("outings/webinar")
    fun getEventsWebinar(): Call<EventsListWrapper>

    @POST("outings/{event_id}/users")
    fun participate(
        @Path("event_id") eventId: Int
    ): Call<EntourageUserResponse>

    @POST("outings/{event_id}/users")
    fun joinAsOrganizer(
        @Path("event_id") eventId: Int,
        @Body body: JoinRoleBody
    ): Call<EntourageUserResponse>


    @DELETE("outings/{event_id}/users")
    fun leaveEvent(
        @Path("event_id") eventId: Int
    ): Call<EntourageUserResponse>

    @GET("outings/{event_id}/users")
    fun getMembers(
        @Path("event_id") eventId: Int,
        @Query("page") page: Int? = null,
        @Query("per")  per:  Int? = null
    ): Call<MembersWrapper>

    @POST("outings/{event_id}/cancel")
    fun cancelEvent(
        @Path("event_id") eventId: Int
    ): Call<EventWrapper>

    @PUT("outings/{event_id}")
    fun updateEvent(
        @Path("event_id") eventId: Int,
        @Body event: ArrayMap<String, Any>
    ): Call<EventWrapper>

    // image_size=high : le backend le prend en compte sur la liste (EN-9671) pour servir la variante
    // pleine largeur des images des discussions
    @GET("outings/{event_id}/chat_messages?image_size=high")
    fun getEventPosts(
        @Path("event_id") eventId: Int,
        @Query("page") page: Int,
        @Query("per") per: Int
    ): Call<PostListWrapper>

    @POST("outings/{event_id}/chat_messages/presigned_upload")
    fun prepareAddPost(
        @Path("event_id") eventId: Int,
        @Body params: RequestContent
    ): Call<PrepareAddPostResponse>

    @POST("outings/presigned_upload")
    fun prepareImageUpload(
        @Body params: social.entourage.android.events.create.PrepareEventImageUploadRepository.Request
    ): Call<social.entourage.android.events.create.PrepareEventImageUploadRepository.Response>

    @GET("outings/{event_id}/chat_messages/{post_id}/comments")
    fun getPostComments(
        @Path("event_id") eventId: Int,
        @Path("post_id") postId: Int,
    ): Call<PostListWrapper>

    @POST("outings/{event_id}/chat_messages")
    fun addPost(
        @Path("event_id") eventId: Int,
        @Body params: ArrayMap<String, Any>
    ): Call<PostWrapper>

    @PUT("outings/{event_id}")
    fun updateEvent(
        @Path("event_id") eventId: Int,
        @Body event: CreateEventWrapper
    ): Call<EventWrapper>

    @PUT("outings/{event_id}/batch_update")
    fun updateEventSiblings(
        @Path("event_id") eventId: Int,
        @Body event: CreateEventWrapper
    ): Call<EventWrapper>

    @GET("outings/{event_id}/chat_messages/{post_id}")
    fun getPostDetail(
        @Path("event_id") eventId: Int,
        @Path("post_id") postId: Int,
        @Query("image_size") size:String
    ): Call<PostWrapper>

    @GET("outings/{outing_id}/chat_messages/{post_id}/details")
    fun getReactionEventPost(
        @Path("outing_id") eventId: Int,
        @Path("post_id") postId: Int,
    ): Call<ResponseBody>

    @GET("outings/{outing_id}/chat_messages/{post_id}/reactions/users")
    fun getDetailsReactionEventPost(
        @Path("outing_id") eventId: Int,
        @Path("post_id") postId: Int,
    ): Call<CompleteReactionsResponse>

    @POST("outings/{outing_id}/chat_messages/{post_id}/reactions")
    fun postReactionEventPost(
        @Path("outing_id") eventId: Int,
        @Path("post_id") postId: Int,
        @Body reactionWrapper: ReactionWrapper
    ): Call<ResponseBody>

    @POST("outings/{outing_id}/users/confirm")
    fun confirmParticipation(
        @Path("outing_id") eventId: Int
    ): Call<ResponseBody>
    @GET("outings")
    fun getAllEventsWithSearchQuery(
        @Query("q") query: String,
        @Query("page") page: Int,
        @Query("per") per: Int
    ): Call<EventsListWrapper>

    @GET("users/{user_id}/outings")
    fun getMyEventsWithSearchQuery(
        @Path("user_id") userId: Int,
        @Query("q") query: String,
        @Query("page") page: Int,
        @Query("per") per: Int
    ): Call<EventsListWrapper>

    @POST("outings/{outing_id}/users/{id}/participate")
    fun participateForUser(
        @Path("outing_id") eventId: Int,
        @Path("id") userId: Int
    ): Call<EntourageUserResponse>

    @POST("outings/{outing_id}/users/{id}/photo_acceptance")
    fun acceptPhotoForUser(
        @Path("outing_id") eventId: Int,
        @Path("id") userId: Int
    ): Call<ResponseBody>

    @POST("outings/{outing_id}/users/{id}/cancel_photo_acceptance")
    fun declinePhotoForUser(
        @Path("outing_id") eventId: Int,
        @Path("id") userId: Int
    ): Call<ResponseBody>

    @POST("outings/{outing_id}/users/{id}/cancel_participation")
    fun cancelParticipationForUser(
        @Path("outing_id") eventId: Int,
        @Path("id") userId: Int
    ): Call<okhttp3.ResponseBody>

}

@KSerializable
data class JoinRoleBody(
    @SerialName("role")
    val role: String
)
