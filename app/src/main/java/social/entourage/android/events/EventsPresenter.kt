package social.entourage.android.events

import android.os.Build
import android.text.Html
import android.widget.Toast
import androidx.collection.ArrayMap
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.ResponseBody
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import social.entourage.android.EntourageApplication
import social.entourage.android.RefreshController
import social.entourage.android.api.model.CompleteReactionsResponse
import social.entourage.android.api.model.EntourageUser
import social.entourage.android.api.model.EventActionLocationFilters
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Post
import social.entourage.android.api.model.ReactionWrapper
import social.entourage.android.api.model.notification.Translation
import social.entourage.android.api.request.CreateEventWrapper
import social.entourage.android.api.request.EntourageUserResponse
import social.entourage.android.api.request.EventWrapper
import social.entourage.android.api.request.EventsListWrapper
import social.entourage.android.api.request.JoinRoleBody
import social.entourage.android.api.request.MembersWrapper
import social.entourage.android.api.request.PostListWrapper
import social.entourage.android.api.request.PostWrapper
import social.entourage.android.api.request.PrepareAddPostResponse
import social.entourage.android.api.request.Report
import social.entourage.android.api.request.ReportWrapper
import social.entourage.android.api.request.RequestContent
import social.entourage.android.api.request.UnreadCountWrapper
import social.entourage.android.events.create.CreateEvent
import social.entourage.android.events.list.EVENTS_PER_PAGE
import social.entourage.android.home.UnreadMessages
import social.entourage.android.ui.ActionSheetFragment
import timber.log.Timber
import java.io.File
import java.io.IOException

class EventsPresenter : ViewModel() {
    val MEMBERS_PER_PAGE = 30

    var unsubscribedParticipantsUpdated = MutableLiveData<Boolean>()

    var getAllMyEvents = MutableLiveData<MutableList<Events>>()
    var getAllEvents = MutableLiveData<MutableList<Events>>()
    var getFilteredEvents = MutableLiveData<MutableList<Events>>()
    var getFilteredMyEvents = MutableLiveData<MutableList<Events>>()
    var getEvent = MutableLiveData<Events>()
    /** Vrai quand le chargement d'un événement a échoué (réseau ou serveur) : la page affiche alors un écran d'erreur avec « Réessayer ». */
    val getEventFailed = MutableLiveData<Boolean>()
    var getEventsPapotages = MutableLiveData<MutableList<Events>>()
    var getEventsWebinar = MutableLiveData<MutableList<Events>>()
    var getEventsFirstSteps = MutableLiveData<MutableList<Events>>()
    var isEventReported = MutableLiveData<Boolean>()
    var isEventDeleted = MutableLiveData<Boolean>()
    var isEventPostReported = MutableLiveData<Boolean>()
    var getAllComments = MutableLiveData<MutableList<Post>>()
    var newEventCreated = MutableLiveData<Events?>()
    var isEventCreated = MutableLiveData<Boolean>()
    var isUserParticipating = MutableLiveData<Boolean>()
    var isUserConfirmedParticipating = MutableLiveData<Boolean>()
    var getMembers = MutableLiveData<MutableList<EntourageUser>>()
    var getMembersReact = MutableLiveData<MutableList<EntourageUser>>()
    var getMembersSearch = MutableLiveData<MutableList<EntourageUser>>()
    var getAllPosts = MutableLiveData<MutableList<Post>>()
    var getCurrentParentPost = MutableLiveData<Post>()
    var hasChangedFilter = MutableLiveData<Boolean>()
    var hasChangedFilterLocationForParentFragment = MutableLiveData<EventActionLocationFilters>()
    var isCreateButtonExtended = MutableLiveData<Boolean>()
    var getMembersReactResponse = MutableLiveData<CompleteReactionsResponse>()
    var allEventsSearch = MutableLiveData<MutableList<Events>>()
    var myEventsSearch = MutableLiveData<MutableList<Events>>()
    
    var hasUserLeftEvent = MutableLiveData<Boolean>()
    var eventCanceled = MutableLiveData<Boolean>()
    var textSizeChange = MutableLiveData<Float>()
    var isEventUpdated = MutableLiveData<Boolean>()
    var hasPost = MutableLiveData<Boolean>()
    var commentPosted = MutableLiveData<Post?>()
    var messageUpdated = MutableLiveData<Post?>()
    var haveToChangePage = MutableLiveData<Boolean>()
    var haveToCreateEvent = MutableLiveData<Boolean>()
    var shouldChangeTopView = MutableLiveData<Boolean>()
    var passSearchMod = MutableLiveData<Boolean>()
    var isSearchMode = false
    var haveChanged = false
    var havelaunchedCreation = false
    val messageDeleted = MutableLiveData<String>()
    private var currentMembersPage      = 1
    private var isLoadingMembers        = false
    private var isLastMembersPage       = false
    val pagedEventMembers = MutableLiveData<MutableList<EntourageUser>>()   // nouvelle LD
    val memberParticipationUpdated = MutableLiveData<Pair<Int, Boolean>>() // (userId, success)
    val photoAcceptanceDone = MutableLiveData<Pair<Int, Boolean>>()        // (userId, success)
    val memberParticipationCanceled = MutableLiveData<Pair<Int, Boolean>>() // (userId, success)

    var isLoading: Boolean = false
    var isLastPage: Boolean = false
    var isLastPageMyEvent: Boolean = false

    var isSendingCreatePost = false
    var hasToHideButton = MutableLiveData<Boolean>()

    var unreadMessages = MutableLiveData<UnreadMessages?>()

    fun changePage() {
        haveChanged = !haveChanged
        haveToChangePage.postValue(haveChanged)
    }

    fun changeTextSize(size: Float) {
        textSizeChange.postValue(size)
    }
    fun changeTopView(shouldHide: Boolean) {
        shouldChangeTopView.postValue(shouldHide)
    }

    fun changeSearchMode() {
        isSearchMode = !isSearchMode
        passSearchMod.postValue(isSearchMode)
    }


    fun hideButton() {
        hasToHideButton.postValue(true)
    }

    fun showButton() {
        hasToHideButton.postValue(false)
    }

    fun launchCreateEvent() {
        havelaunchedCreation = !havelaunchedCreation
        haveToCreateEvent.postValue(havelaunchedCreation)
    }

    fun resetAllEvent() {
        this.getAllMyEvents.value?.clear()
    }

    fun resetMyEvent() {
        this.getAllEvents.value?.clear()
    }

    fun changedFilterFromUpperFragment() {
        hasChangedFilter.postValue(true)
    }

    fun tellParentFragmentToupdateLocation(filter: EventActionLocationFilters) {
        hasChangedFilterLocationForParentFragment.postValue(filter)
    }

    fun tellParentFragmentToMoveButton(isExtended: Boolean) {
        isCreateButtonExtended.postValue(isExtended)
    }

    fun getMyEvents(userId: Int, page: Int, per: Int,travelDistance: Int?,
                    latitude: Double?, longitude: Double?) {
        EntourageApplication.get().apiModule.eventsRequest.getMyEvents(userId, page, per, travelDistance, latitude, longitude)
            .enqueue(object : Callback<EventsListWrapper> {
                override fun onResponse(
                    call: Call<EventsListWrapper>,
                    response: Response<EventsListWrapper>
                ) {

                    response.body()?.let { allEventsWrapper ->
                        if (allEventsWrapper.allEvents.size < EVENTS_PER_PAGE) isLastPageMyEvent = true
                        getAllMyEvents.postValue(allEventsWrapper.allEvents)
                    }
                }

                override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                }
            })
    }

    fun getEventsPapotages() {
        EntourageApplication.get().apiModule.eventsRequest.getEventsPapotages()
            .enqueue(object : Callback<EventsListWrapper> {
                override fun onResponse(
                    call: Call<EventsListWrapper>,
                    response: Response<EventsListWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { eventsListWrapper ->
                            getEventsPapotages.value = eventsListWrapper.allEvents
                        }
                    }
                }

                override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                    Timber.wtf("wtf error %s", t.message)
                }
            })
    }

    fun getEventsFirstSteps() {
        EntourageApplication.get().apiModule.eventsRequest.getEventListWelcome()
            .enqueue(object : Callback<EventsListWrapper> {
                override fun onResponse(
                    call: Call<EventsListWrapper>,
                    response: Response<EventsListWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { eventsListWrapper ->
                            getEventsFirstSteps.value = eventsListWrapper.allEvents
                        }
                    }
                }

                override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                    Timber.wtf("wtf error %s", t.message)
                }
            })
    }

    fun getEventsWebinar() {
        EntourageApplication.get().apiModule.eventsRequest.getEventsWebinar()
            .enqueue(object : Callback<EventsListWrapper> {
                override fun onResponse(
                    call: Call<EventsListWrapper>,
                    response: Response<EventsListWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { eventsListWrapper ->
                            getEventsWebinar.value = eventsListWrapper.allEvents
                        }
                    }
                }

                override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                    Timber.wtf("wtf error %s", t.message)
                }
            })
    }

    private var searchMembersCall: Call<MembersWrapper>? = null

    fun searchEventMembers(eventId: Int, query: String) {
        // La recherche part à chaque lettre tapée : on annule la requête précédente pour
        // qu'une réponse arrivée en retard n'écrase pas celle de la saisie la plus récente.
        searchMembersCall?.cancel()
        val call = EntourageApplication.get().apiModule.eventsRequest
            .getMembersSearch(eventId, query)
        searchMembersCall = call
        call.enqueue(object : Callback<MembersWrapper> {
            override fun onResponse(
                call: Call<MembersWrapper>,
                response: Response<MembersWrapper>
            ) {
                if (call.isCanceled) return
                if (response.isSuccessful) {
                    val result = response.body()?.users ?: mutableListOf()
                    getMembersSearch.value = result
                } else {
                    getMembersSearch.value = mutableListOf()
                }
            }

            override fun onFailure(call: Call<MembersWrapper>, t: Throwable) {
                if (call.isCanceled) return
                getMembersSearch.value = mutableListOf()
            }
        })
    }

    fun getMyEventsWithFilter(
        userId: Int, page: Int, per: Int, interests: String, travelDistance: Int?,
        latitude: Double?, longitude: Double?, period: String,
        reservedFemale: Boolean? = null, format: String? = null, entourageOnly: Boolean? = null
    ) {
        EntourageApplication.get().apiModule.eventsRequest.getMyEventsWithFilter(
            userId, page, per, interests, travelDistance, latitude, longitude, period,
            reservedFemale, format, entourageOnly
        ).enqueue(object : Callback<EventsListWrapper> {
            override fun onResponse(
                call: Call<EventsListWrapper>,
                response: Response<EventsListWrapper>
            ) {
                response.body()?.let { allEventsWrapper ->
                    if (allEventsWrapper.allEvents.size < EVENTS_PER_PAGE) isLastPageMyEvent = true
                    getFilteredMyEvents.postValue(allEventsWrapper.allEvents)
                }
            }

            override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                Timber.tag("EventsPresenter").e("Failed to fetch filtered my events: ${t.message}")
            }
        })
    }

    fun hasChangedFilter() {
        hasChangedFilter.postValue(false)
    }

    fun getAllEvents(
        page: Int, per: Int, distance: Int?, latitude: Double?,
        longitude: Double?, period: String
    ) {
        EntourageApplication.get().apiModule.eventsRequest.getAllEvents(
            page, per, distance, latitude, longitude, period
        ).enqueue(object : Callback<EventsListWrapper> {
            override fun onResponse(
                call: Call<EventsListWrapper>,
                response: Response<EventsListWrapper>
            ) {
                response.body()?.let { allEventsWrapper ->
                    if (allEventsWrapper.allEvents.size < EVENTS_PER_PAGE) isLastPage = true
                    getAllEvents.postValue(allEventsWrapper.allEvents)
                }
            }

            override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
            }
        })
    }

    fun getAllEventsWithFilter(
        page: Int, per: Int, interests: String, travelDistance: Int?,
        latitude: Double?, longitude: Double?, period: String,
        reservedFemale: Boolean? = null, format: String? = null, entourageOnly: Boolean? = null
    ) {
        EntourageApplication.get().apiModule.eventsRequest.getAllEventsWithFilter(
            page, per, interests, travelDistance, latitude, longitude, period,
            reservedFemale, format, entourageOnly
        ).enqueue(object : Callback<EventsListWrapper> {
            override fun onResponse(
                call: Call<EventsListWrapper>,
                response: Response<EventsListWrapper>
            ) {
                response.body()?.let { allEventsWrapper ->
                    if (allEventsWrapper.allEvents.size < EVENTS_PER_PAGE) isLastPage = true
                    getFilteredEvents.postValue(allEventsWrapper.allEvents)
                }
            }

            override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                Timber.tag("EventsPresenter").e("Failed to fetch filtered events: ${t.message}")
            }
        })
    }

    fun createEvent(event: CreateEvent) {
        EntourageApplication.get().apiModule.eventsRequest.createEvent(CreateEventWrapper(event))
            .enqueue(object : Callback<EventWrapper> {
                override fun onResponse(
                    call: Call<EventWrapper>,
                    response: Response<EventWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let {
                            isEventCreated.value = true
                            newEventCreated.value = it.event
                        } ?: run {
                            isEventCreated.value = false
                            newEventCreated.value = null
                        }
                    } else {
                        isEventCreated.value = false
                        newEventCreated.value = null
                    }
                }

                override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                    isEventCreated.value = false
                    newEventCreated.value = null
                }
            })
    }

    fun sendReport(
        id: Int,
        reason: String,
        selectedSignalsIdList: MutableList<String>
    ) {
        val userRequest = EntourageApplication.get().apiModule.eventsRequest
        val call = userRequest.reportEvent(
            id, ReportWrapper(Report(reason, selectedSignalsIdList))
        )

        call.enqueue(object : Callback<ResponseBody> {
            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                isEventReported.value = false
            }

            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                isEventReported.value = response.isSuccessful
            }
        })
    }

    fun sendPostReport(
        id: Int,
        postId: Int,
        reason: String,
        selectedSignalsIdList: MutableList<String>
    ) {
        val userRequest = EntourageApplication.get().apiModule.eventsRequest
        val call = userRequest.reportEventPost(
            id, postId, ReportWrapper(Report(reason, selectedSignalsIdList))
        )
        call.enqueue(object : Callback<ResponseBody> {
            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                isEventPostReported.value = false
            }

            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                isEventPostReported.value = response.isSuccessful
            }
        })
    }

    fun deletedEventPost(
        id: Int,
        postId: Int
    ) {
        val userRequest = EntourageApplication.get().apiModule.eventsRequest
        val call = userRequest.deleteEventPost(id, postId)
        call.enqueue(object : Callback<ResponseBody> {
            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                isEventDeleted.value = false
            }

            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                isEventDeleted.value = response.isSuccessful
            }
        })
    }

    fun getEvent(id: String) {
        EntourageApplication.get().apiModule.eventsRequest.getEvent(id)
            .enqueue(object : Callback<EventWrapper> {
                override fun onResponse(
                    call: Call<EventWrapper>,
                    response: Response<EventWrapper>
                ) {
                    val event = if (response.isSuccessful) response.body()?.event else null
                    if (event == null) {
                        getEventFailed.value = true
                        return
                    }
                    getEventFailed.value = false
                    getEvent.value = event
                    if (getEvent.value?.signable != null) {
                        ActionSheetFragment.isSignable = getEvent.value?.signable!!
                    }
                }
                override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                    Timber.wtf("wtf error %s", t.message)
                    getEventFailed.value = true
                }
            })
    }

    fun getEventSensibilisation() {
        EntourageApplication.get().apiModule.eventsRequest.getEventSensibilisation()
            .enqueue(object : Callback<EventWrapper> {
                override fun onResponse(
                    call: Call<EventWrapper>,
                    response: Response<EventWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { eventWrapper ->
                            getEvent.value = eventWrapper.event
                        }
                    }

                }

                override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                    Timber.wtf("wtf error %s", t.message)
                }
            })
    }

    fun participate(eventId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.participate(eventId)
            .enqueue(object : Callback<EntourageUserResponse> {
                override fun onResponse(
                    call: Call<EntourageUserResponse>,
                    response: Response<EntourageUserResponse>
                ) {
                    isUserParticipating.value =
                        response.isSuccessful && response.body()?.user != null
                    RefreshController.shouldRefreshEventFragment =
                        response.isSuccessful && response.body()?.user != null
                }

                override fun onFailure(call: Call<EntourageUserResponse>, t: Throwable) {
                    isUserParticipating.value = false
                }
            })
    }

    fun joinAsOrganizer(eventId: Int) {
        val roleBody = JoinRoleBody(role = "organizer")
        EntourageApplication.get().apiModule.eventsRequest.joinAsOrganizer(eventId, roleBody)
            .enqueue(object : Callback<EntourageUserResponse> {
                override fun onResponse(
                    call: Call<EntourageUserResponse>,
                    response: Response<EntourageUserResponse>
                ) {
                    isUserParticipating.value =
                        response.isSuccessful && response.body()?.user != null
                    RefreshController.shouldRefreshEventFragment =
                        response.isSuccessful && response.body()?.user != null
                }

                override fun onFailure(call: Call<EntourageUserResponse>, t: Throwable) {
                    isUserParticipating.value = false
                }
            })
    }


    fun leaveEvent(eventId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.leaveEvent(eventId)
            .enqueue(object : Callback<EntourageUserResponse> {
                override fun onResponse(
                    call: Call<EntourageUserResponse>,
                    response: Response<EntourageUserResponse>
                ) {
                    hasUserLeftEvent.value =
                        response.isSuccessful && response.body()?.user != null
                    RefreshController.shouldRefreshEventFragment =
                        response.isSuccessful && response.body()?.user != null
                }

                override fun onFailure(call: Call<EntourageUserResponse>, t: Throwable) {
                    hasUserLeftEvent.value = false
                }
            })
    }

    fun getEventMembersSearch(searchTxt: String) {
        val listTmp: MutableList<EntourageUser> = mutableListOf()
        getMembers.value?.forEach {
            if (it.displayName?.lowercase()?.contains(searchTxt.lowercase()) == true) {
                listTmp.add(it)
            }
        }
        getMembersSearch.value = listTmp
    }

    fun getEventMembers(eventId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.getMembers(eventId)
            .enqueue(object : Callback<MembersWrapper> {
                override fun onResponse(
                    call: Call<MembersWrapper>,
                    response: Response<MembersWrapper>
                ) {
                    response.body()?.let { allMembersWrapper ->
                        getMembers.value = allMembersWrapper.users
                    }
                }

                override fun onFailure(call: Call<MembersWrapper>, t: Throwable) {
                }
            })
    }

    fun cancelEvent(eventId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.cancelEvent(eventId)
            .enqueue(object : Callback<EventWrapper> {
                override fun onResponse(
                    call: Call<EventWrapper>,
                    response: Response<EventWrapper>
                ) {
                    eventCanceled.value =
                        response.isSuccessful && response.body()?.event != null
                }

                override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                }
            })
    }

    fun updateEvent(eventId: Int, eventEdited: ArrayMap<String, Any>) {
        EntourageApplication.get().apiModule.eventsRequest.updateEvent(eventId, eventEdited)
            .enqueue(object : Callback<EventWrapper> {
                override fun onResponse(
                    call: Call<EventWrapper>,
                    response: Response<EventWrapper>
                ) {
                    isEventUpdated.value = response.isSuccessful && response.body()?.event != null
                }

                override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                    isEventUpdated.value = false
                }
            })
    }

    fun getEventPosts(eventId: Int, page: Int, per: Int) {
        EntourageApplication.get().apiModule.eventsRequest.getEventPosts(eventId, page, per)
            .enqueue(object : Callback<PostListWrapper> {
                override fun onResponse(
                    call: Call<PostListWrapper>,
                    response: Response<PostListWrapper>
                ) {
                    response.body()?.let { allPostsWrapper ->
                        getAllPosts.value = allPostsWrapper.posts
                    }
                }

                override fun onFailure(call: Call<PostListWrapper>, t: Throwable) {
                }
            })
    }

    fun addPost(message: String?, file: File, eventId: Int) {
        if (isSendingCreatePost) return
        isSendingCreatePost = true
        val request = RequestContent("image/jpeg")
        EntourageApplication.get().apiModule.eventsRequest.prepareAddPost(eventId, request)
            .enqueue(object : Callback<PrepareAddPostResponse> {
                override fun onResponse(
                    call: Call<PrepareAddPostResponse>,
                    response: Response<PrepareAddPostResponse>
                ) {
                    if (response.isSuccessful) {
                        val presignedUrl = response.body()?.presignedUrl
                        val uploadKey = response.body()?.uploadKey
                        presignedUrl?.let {
                            isSendingCreatePost = true
                            uploadFile(eventId, file, presignedUrl, uploadKey, message)
                        } ?: run { isSendingCreatePost = false }
                    } else {
                        isSendingCreatePost = false
                    }
                }

                override fun onFailure(call: Call<PrepareAddPostResponse>, t: Throwable) {
                    isSendingCreatePost = false
                }
            })
    }

    fun addPost(eventId: Int, params: ArrayMap<String, Any>) {
        if (isSendingCreatePost) return
        isSendingCreatePost = true
        EntourageApplication.get().apiModule.eventsRequest.addPost(eventId, params)
            .enqueue(object : Callback<PostWrapper> {
                override fun onResponse(call: Call<PostWrapper>, response: Response<PostWrapper>) {
                    // release the lock on BOTH paths
                    isSendingCreatePost = false
                    hasPost.value = response.isSuccessful
                    // Optionally expose the created post if needed:
                    // commentPosted.value = response.body()?.post
                }
                override fun onFailure(call: Call<PostWrapper>, t: Throwable) {
                    isSendingCreatePost = false
                    hasPost.value = false
                }
            })
    }

    fun uploadFile(
        eventId: Int,
        file: File,
        presignedUrl: String,
        uploadKey: String?,
        message: String?
    ) {
        val client: OkHttpClient = EntourageApplication.get().apiModule.okHttpClient
        val requestBody = file.asRequestBody("image/jpeg".toMediaTypeOrNull())
        val request = Request.Builder().url(presignedUrl).put(requestBody).build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                Timber.e("uploadFile failure: ${e.message}")
                isSendingCreatePost = false
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                if (!response.isSuccessful) {
                    Timber.e("uploadFile http ${response.code}")
                    isSendingCreatePost = false
                    return
                }
                // Build payload only after a successful upload
                val messageChat = ArrayMap<String, Any>().apply {
                    put("image_url", uploadKey ?: "")
                    if (!message.isNullOrBlank()) {
                        put("content", message)
                    }
                }
                val chatMessage = ArrayMap<String, Any>().apply {
                    put("chat_message", messageChat)
                }
                // Hand off to the JSON create call (it will toggle the flag itself)
                isSendingCreatePost = false
                addPost(eventId, chatMessage)
            }
        })
    }


    fun getCurrentParentPost(eventId: Int, postId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.getPostDetail(eventId, postId, "high")
            .enqueue(object : Callback<PostWrapper> {
                override fun onResponse(
                    call: Call<PostWrapper>,
                    response: Response<PostWrapper>
                ) {
                    response.body()?.let { post ->
                        getCurrentParentPost.value = post.post
                    }
                }

                override fun onFailure(call: Call<PostWrapper>, t: Throwable) {
                }
            })
    }

    fun getPostComments(eventId: Int, postId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.getPostComments(eventId, postId)
            .enqueue(object : Callback<PostListWrapper> {
                override fun onResponse(
                    call: Call<PostListWrapper>,
                    response: Response<PostListWrapper>
                ) {
                    response.body()?.let { allCommentsWrapper ->
                        getAllComments.value = allCommentsWrapper.posts
                    }
                }

                override fun onFailure(call: Call<PostListWrapper>, t: Throwable) {
                }
            })
    }

    fun addComment(eventId: Int, comment: Post?) {
        val messageChat = ArrayMap<String, Any>()
        messageChat["content"] = comment?.content
        messageChat["parent_id"] = comment?.postId.toString()
        val chatMessage = ArrayMap<String, Any>()
        chatMessage["chat_message"] = messageChat
        EntourageApplication.get().apiModule.eventsRequest.addPost(eventId, chatMessage)
            .enqueue(object : Callback<PostWrapper> {
                override fun onResponse(
                    call: Call<PostWrapper>,
                    response: Response<PostWrapper>
                ) {
                    commentPosted.value = response.body()?.post
                }

                override fun onFailure(call: Call<PostWrapper>, t: Throwable) {
                    // Peut être un vrai échec réseau, ou une exception de désérialisation
                    // Retrofit/Gson sur une réponse pourtant réussie (cf. le même bug déjà
                    // repéré côté groupe : "Erreur de publication" affiché malgré un 201, ET en
                    // double puisque le commentaire arrive quand même par le websocket). Une
                    // IOException est un vrai échec réseau ; toute autre exception ici ne peut
                    // venir que de la désérialisation d'une réponse pourtant reçue — pas la
                    // peine d'afficher l'échec, le websocket se charge d'insérer le message
                    // confirmé.
                    Timber.e(t, "EventsPresenter.addComment: onFailure (network error OR response parsing exception)")
                    if (t is java.io.IOException) {
                        commentPosted.value = null
                    }
                }
            })
    }

    fun updatePost(eventId: Int, postId: Int, newContent: String) {
        val params = ArrayMap<String, Any>()
        params["content"] = newContent
        EntourageApplication.get().apiModule.eventsRequest.updatePost(eventId, postId, params)
            .enqueue(object : Callback<PostWrapper> {
                override fun onResponse(call: Call<PostWrapper>, response: Response<PostWrapper>) {
                    messageUpdated.value = withFreshEditedContent(response.body()?.post, newContent)
                }

                override fun onFailure(call: Call<PostWrapper>, t: Throwable) {
                    Timber.e(t, "EventsPresenter.updatePost: onFailure (network error OR response parsing exception)")
                    messageUpdated.value = null
                }
            })
    }

    /** cf. DiscussionsPresenter.withFreshEditedContent : même contournement du même bug
     * (content_translations(_html) pas encore resynchronisé juste après le PATCH). */
    private fun withFreshEditedContent(post: Post?, newContentHtml: String): Post? {
        post ?: return null
        val plain = Html.fromHtml(newContentHtml, Html.FROM_HTML_MODE_LEGACY).toString()
        return Post(
            id = post.id,
            content = newContentHtml,
            contentHtml = newContentHtml,
            contentTranslations = Translation(
                translation = plain,
                original = plain,
                fromLang = post.contentTranslations?.fromLang,
                toLang = post.contentTranslations?.toLang
            ),
            contentTranslationsHtml = Translation(
                translation = newContentHtml,
                original = newContentHtml,
                fromLang = post.contentTranslationsHtml?.fromLang,
                toLang = post.contentTranslationsHtml?.toLang
            ),
            user = post.user,
            createdTime = post.createdTime,
            messageType = post.messageType,
            postId = post.postId,
            hasComments = post.hasComments,
            commentsCount = post.commentsCount,
            imageUrl = post.imageUrl,
            status = post.status,
            reactions = post.reactions,
            read = post.read,
            reactionId = post.reactionId,
            idInternal = post.idInternal,
            survey = post.survey,
            surveyResponse = post.surveyResponse,
            autoPostFrom = post.autoPostFrom,
        )
    }

    fun updateEvent(eventId: Int, eventEdited: CreateEvent) {
        EntourageApplication.get().apiModule.eventsRequest.updateEvent(
            eventId,
            CreateEventWrapper(eventEdited)
        ).enqueue(object : Callback<EventWrapper> {
            override fun onResponse(
                call: Call<EventWrapper>,
                response: Response<EventWrapper>
            ) {
                isEventUpdated.value = response.isSuccessful && response.body()?.event != null
            }

            override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                isEventUpdated.value = false
            }
        })
    }

    fun updateEventSiblings(eventId: Int, eventEdited: CreateEvent) {
        EntourageApplication.get().apiModule.eventsRequest.updateEventSiblings(
            eventId,
            CreateEventWrapper(eventEdited)
        ).enqueue(object : Callback<EventWrapper> {
            override fun onResponse(
                call: Call<EventWrapper>,
                response: Response<EventWrapper>
            ) {
                isEventUpdated.value = response.isSuccessful && response.body()?.event != null
            }

            override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                isEventUpdated.value = false
            }
        })
    }

    fun getUnreadCount() {
        EntourageApplication.get().apiModule.userRequest.getUnreadCountForUser()
            .enqueue(object : Callback<UnreadCountWrapper> {
                override fun onResponse(
                    call: Call<UnreadCountWrapper>,
                    response: Response<UnreadCountWrapper>
                ) {
                    if (response.isSuccessful) {
                        unreadMessages.value = response.body()?.unreadMessages
                    }
                }

                override fun onFailure(call: Call<UnreadCountWrapper>, t: Throwable) {
                    unreadMessages.value = null
                }
            })
    }

    fun reactToPost(eventId: Int, postId: Int, reactionId: Int, onComplete: (Boolean) -> Unit = {}) {
        val reactionWrapper = ReactionWrapper()
        reactionWrapper.reactionId = reactionId

        EntourageApplication.get().apiModule.eventsRequest.postReactionEventPost(
            eventId,
            postId,
            reactionWrapper
        ).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {
                onComplete(response.isSuccessful)
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Timber.tag("EventPresenter").d("deleteReactToPost onFailure: $t")
            }
        })
    }

    /**
     * [onComplete] permet à l'appelant d'enchaîner un POST juste après (changement de
     * réaction) : le serveur refuse un ajout tant que l'ancienne réaction existe encore
     * ("User can only react once"), donc on ne peut pas tirer delete/add en parallèle.
     */
    fun deleteReactToPost(eventId: Int, postId: Int, onComplete: (Boolean) -> Unit = {}) {
        EntourageApplication.get().apiModule.eventsRequest.deleteReactionAnEventPost(
            eventId,
            postId
        ).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {
                onComplete(response.isSuccessful)
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Timber.tag("deleteReactToPost").d("deleteReactToPost onFailure: $t")
            }
        })
    }

    fun getReactDetails(eventId: Int, postId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.getDetailsReactionEventPost(
            eventId,
            postId
        ).enqueue(object : Callback<CompleteReactionsResponse> {
            override fun onResponse(
                call: Call<CompleteReactionsResponse>,
                response: Response<CompleteReactionsResponse>
            ) {
                if (response.isSuccessful) {
                    response.body()?.let {
                        getMembersReactResponse.value = it
                    }
                } else {
                    Timber.e("getReactDetails: ${response.errorBody()?.string()}")
                }
            }

            override fun onFailure(call: Call<CompleteReactionsResponse>, t: Throwable) {
                Timber.e("getReactDetails: $t")
            }
        })
    }

    fun confirmParticipation(eventId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.confirmParticipation(eventId)
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                    if (response.isSuccessful) {
                        Timber.tag("EventsPresenter").d("Participation confirmée avec succès.")
                        isUserConfirmedParticipating.value = true
                    } else {
                        Toast.makeText(EntourageApplication.get(), "Échec de la confirmation de participation.", Toast.LENGTH_SHORT)
                            .show()
                        Timber.tag("EventsPresenter").d("Échec de la confirmation de participation.")
                        isUserConfirmedParticipating.value = false
                    }
                }

                override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                    Timber.tag("EventsPresenter").e("Échec de l'appel réseau: ${t.message}")
                    isUserConfirmedParticipating.value = false
                }
            })
    }
    fun getAllEventsWithSearchQuery(query: String, page: Int, per: Int) {
        EntourageApplication.get().apiModule.eventsRequest.getAllEventsWithSearchQuery(query, page, per)
            .enqueue(object : Callback<EventsListWrapper> {
                override fun onResponse(call: Call<EventsListWrapper>, response: Response<EventsListWrapper>) {
                    response.body()?.let { allEventsWrapper ->
                        allEventsSearch.value = allEventsWrapper.allEvents
                    }
                }

                override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                    // Gérer l'échec
                }
            })
    }

    fun getMyEventsWithSearchQuery(userId: Int, query: String, page: Int, per: Int) {
        EntourageApplication.get().apiModule.eventsRequest.getMyEventsWithSearchQuery(userId, query, page, per)
            .enqueue(object : Callback<EventsListWrapper> {
                override fun onResponse(call: Call<EventsListWrapper>, response: Response<EventsListWrapper>) {
                    response.body()?.let { allEventsWrapper ->
                        if (page == 1) {
                            myEventsSearch.value = allEventsWrapper.allEvents
                        } else {
                            val currentList = myEventsSearch.value ?: mutableListOf()
                            currentList.addAll(allEventsWrapper.allEvents)
                            myEventsSearch.value = currentList
                        }
                    }
                }

                override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
                    // Gérer l'échec
                }
            })
    }

    fun getEventSmallTalk() {
        EntourageApplication.get().apiModule.eventsRequest.getEventSmallTalk()
            .enqueue(object : Callback<EventWrapper> {
                override fun onResponse(
                    call: Call<EventWrapper>,
                    response: Response<EventWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { eventWrapper ->
                            getEvent.value = eventWrapper.event
                        }
                    }

                }

                override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                    Timber.wtf("wtf error %s", t.message)
                }
            })
    }

    fun resetEventMembersPaging() {
        currentMembersPage   = 1
        isLastMembersPage    = false
        pagedEventMembers.value = mutableListOf()
    }

    fun loadEventMembers(eventId: Int) {
        if (isLoadingMembers || isLastMembersPage) return
        isLoadingMembers = true

        EntourageApplication.get()
            .apiModule
            .eventsRequest
            .getMembers(eventId, currentMembersPage, MEMBERS_PER_PAGE)
            .enqueue(object : Callback<MembersWrapper> {

                override fun onResponse(
                    call: Call<MembersWrapper>,
                    resp: Response<MembersWrapper>
                ) {
                    isLoadingMembers = false
                    if (resp.isSuccessful) {
                        val newData = resp.body()?.users ?: mutableListOf()
                        if (newData.size < MEMBERS_PER_PAGE) isLastMembersPage = true
                        currentMembersPage++

                        val merged = pagedEventMembers.value ?: mutableListOf()
                        merged.addAll(newData)
                        pagedEventMembers.value = merged
                    }
                }

                override fun onFailure(call: Call<MembersWrapper>, t: Throwable) {
                    isLoadingMembers = false
                }
            })
    }
    fun participateForUser(eventId: Int, userId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.participateForUser(eventId, userId)
            .enqueue(object : Callback<EntourageUserResponse> {
                override fun onResponse(
                    call: Call<EntourageUserResponse>,
                    response: Response<EntourageUserResponse>
                ) {
                    val ok = response.isSuccessful && response.body()?.user != null
                    memberParticipationUpdated.postValue(userId to ok)
                    if (ok) {
                        RefreshController.shouldRefreshEventFragment = true
                    }
                }

                override fun onFailure(call: Call<EntourageUserResponse>, t: Throwable) {
                    memberParticipationUpdated.postValue(userId to false)
                }
            })
    }

    fun acceptPhotoForUser(eventId: Int, userId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.acceptPhotoForUser(eventId, userId)
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(
                    call: Call<ResponseBody>,
                    response: Response<ResponseBody>
                ) {
                    photoAcceptanceDone.postValue(userId to response.isSuccessful)
                }

                override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                    photoAcceptanceDone.postValue(userId to false)
                }
            })
    }
    fun declinePhotoForUser(eventId: Int, userId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.declinePhotoForUser(eventId, userId)
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(
                    call: Call<ResponseBody>,
                    response: Response<ResponseBody>
                ) {
                    photoAcceptanceDone.postValue(userId to response.isSuccessful)
                }

                override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                    photoAcceptanceDone.postValue(userId to false)
                }
            })
    }

    fun cancelParticipationForUser(eventId: Int, userId: Int) {
        EntourageApplication.get().apiModule.eventsRequest.cancelParticipationForUser(eventId, userId)
            .enqueue(object : retrofit2.Callback<okhttp3.ResponseBody> {
                override fun onResponse(
                    call: retrofit2.Call<okhttp3.ResponseBody>,
                    response: retrofit2.Response<okhttp3.ResponseBody>
                ) {
                    memberParticipationCanceled.postValue(userId to response.isSuccessful)
                    if (response.isSuccessful) {
                        RefreshController.shouldRefreshEventFragment = true
                    }
                }

                override fun onFailure(
                    call: retrofit2.Call<okhttp3.ResponseBody>,
                    t: Throwable
                ) {
                    memberParticipationCanceled.postValue(userId to false)
                }
            })
    }







    fun updateUnsubscribedParticipants(eventId: Int, offerHelp: Int, askForHelp: Int, female: Int) {
        EntourageApplication.get().apiModule.eventsRequest.updateUnsubscribedParticipants(eventId, offerHelp, askForHelp, female)
            .enqueue(object : Callback<EventWrapper> {
                override fun onResponse(
                    call: Call<EventWrapper>,
                    response: Response<EventWrapper>
                ) {
                    if (response.isSuccessful) {
                        unsubscribedParticipantsUpdated.value = true
                    } else {
                        unsubscribedParticipantsUpdated.value = false
                    }
                }

                override fun onFailure(call: Call<EventWrapper>, t: Throwable) {
                    unsubscribedParticipantsUpdated.value = false
                }
            })
    }
}
