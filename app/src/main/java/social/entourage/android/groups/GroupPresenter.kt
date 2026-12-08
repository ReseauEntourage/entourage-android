package social.entourage.android.groups

import android.os.Build
import android.text.Html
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
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Group
import social.entourage.android.api.model.Post
import social.entourage.android.api.model.ReactionWrapper
import social.entourage.android.api.model.notification.Translation
import social.entourage.android.api.request.EntourageUserResponse
import social.entourage.android.api.request.EventsListWrapper
import social.entourage.android.api.request.GroupWrapper
import social.entourage.android.api.request.GroupsListWrapper
import social.entourage.android.api.request.MembersWrapper
import social.entourage.android.api.request.PostListWrapper
import social.entourage.android.api.request.PostWrapper
import social.entourage.android.api.request.PrepareAddPostResponse
import social.entourage.android.api.request.Report
import social.entourage.android.api.request.ReportWrapper
import social.entourage.android.api.request.RequestContent
import social.entourage.android.api.request.UnreadCountWrapper
import social.entourage.android.groups.details.feed.CreatePostGroupActivity
import social.entourage.android.groups.list.groupPerPage
import social.entourage.android.home.UnreadMessages
import timber.log.Timber
import java.io.File
import java.io.IOException

class GroupPresenter: ViewModel() {
    val MEMBERS_PER_PAGE = 30

    var isGroupCreated = MutableLiveData<Boolean>()
    var getGroup = MutableLiveData<Group>()
    var getFilteredGroups = MutableLiveData<MutableList<Group>>()
    var getAllGroups = MutableLiveData<MutableList<Group>>()
    var getGroupsSearch = MutableLiveData<MutableList<Group>>()
    var getAllMyGroups = MutableLiveData<MutableList<Group>>()
    var getFilteredMyGroups = MutableLiveData<MutableList<Group>>()
    var getAllComments = MutableLiveData<MutableList<Post>>()
    var getMembers = MutableLiveData<MutableList<EntourageUser>>()
    var getMembersReact = MutableLiveData<MutableList<EntourageUser>>()
    var getMembersReactResponse = MutableLiveData<CompleteReactionsResponse>()
    var getMembersSearch = MutableLiveData<MutableList<EntourageUser>>()
    var isGroupUpdated = MutableLiveData<Boolean>()
    var newGroupCreated = MutableLiveData<Group>()
    var hasUserJoinedGroup = MutableLiveData<Boolean>()
    var hasUserLeftGroup = MutableLiveData<Boolean>()
    var getAllPosts = MutableLiveData<MutableList<Post>>()
    var hasPost = MutableLiveData<Boolean>()
    var commentPosted = MutableLiveData<Post?>()
    var messageUpdated = MutableLiveData<Post?>()
    var isGroupReported = MutableLiveData<Boolean>()
    var isPostReported = MutableLiveData<Boolean>()
    var isPostDeleted = MutableLiveData<Boolean>()
    var getAllEvents = MutableLiveData<MutableList<Events>>()
    var getCurrentParentPost = MutableLiveData<Post>()
    var haveReacted = MutableLiveData<Int>()

    var isPageHaveToChange = MutableLiveData<Boolean>()
    var isLoading: Boolean = false
    var isLastPage: Boolean = false
    var isChangingPage: Boolean = false

    var isSendingCreatePost = false

    var unreadMessages = MutableLiveData<UnreadMessages?>()
    var errorMessageGenerated:String = ""
    var errorMessageRecovered:String = ""

    var getAllGroupSearch = MutableLiveData<MutableList<Group>>()
    var getMyGroupSearch = MutableLiveData<MutableList<Group>>()
    private var currentMembersPage      = 1
    private var isLoadingMembers        = false
    private var isLastMembersPage       = false
    val pagedMembers = MutableLiveData<MutableList<EntourageUser>>()


    var page_search = 0
    var groupSearch = MutableLiveData<MutableList<Group>>()
    var isLastPageSearch: Boolean = false
    fun createGroup(group: Group) {
        EntourageApplication.get().apiModule.groupRequest.createGroup(GroupWrapper(group))
            .enqueue(object : Callback<GroupWrapper> {
                override fun onResponse(
                    call: Call<GroupWrapper>,
                    response: Response<GroupWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let {
                            isGroupCreated.value = true
                            newGroupCreated.value = it.group
                        } ?: run {
                            isGroupCreated.value = false
                        }
                    } else {
                        isGroupCreated.value = false
                    }
                }

                override fun onFailure(call: Call<GroupWrapper>, t: Throwable) {
                    isGroupCreated.value = false
                }
            })
    }

    fun onDiscoverButtonChanged(){
        isChangingPage = !isChangingPage
        this.isPageHaveToChange.postValue(isChangingPage)
    }

    fun reactToPost(groupId:Int, postId:Int, reactionId:Int, onComplete: (Boolean) -> Unit = {}){
        var reactionWrapper = ReactionWrapper()
        reactionWrapper.reactionId = reactionId

        EntourageApplication.get().apiModule.groupRequest.postReactionGroupPost(groupId,postId,reactionWrapper).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {
                onComplete(response.isSuccessful)
            }
            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Timber.tag("GroupPresenter").d("onFailure: $t")
                onComplete(false)
            }
        })
    }

    fun getAllGroupsWithFilter(page: Int, per: Int, interests: String, radius: Int, latitude: Double?, longitude: Double?) {
        EntourageApplication.get().apiModule.groupRequest.getAllGroupswithFilter(page, per, interests, radius, latitude, longitude)
            .enqueue(object : Callback<GroupsListWrapper> {
                override fun onResponse(call: Call<GroupsListWrapper>, response: Response<GroupsListWrapper>) {
                    response.body()?.let { allGroupsWrapper ->
                        if (allGroupsWrapper.allGroups.size < groupPerPage) isLastPage = true
                        getAllGroups.value = allGroupsWrapper.allGroups
                    }
                }

                override fun onFailure(call: Call<GroupsListWrapper>, t: Throwable) {
                    // Handle failure
                }
            })
    }

    fun getMyGroupsWithFilter(userId: Int, page: Int, per: Int, interests: String, radius: Int, latitude: Double?, longitude: Double?) {
        EntourageApplication.get().apiModule.groupRequest.getMyGroupswithFilter(userId, page, per, interests, radius, latitude, longitude)
            .enqueue(object : Callback<GroupsListWrapper> {
                override fun onResponse(call: Call<GroupsListWrapper>, response: Response<GroupsListWrapper>) {
                    response.body()?.let { allGroupsWrapper ->
                        // Ne touche pas à isLastPage : il pilote la pagination de « tous les groupes »,
                        // alors que « mes groupes » est chargé d'un bloc (100) et compte souvent moins de 10 entrées.
                        getAllMyGroups.value = allGroupsWrapper.allGroups
                    }
                }

                override fun onFailure(call: Call<GroupsListWrapper>, t: Throwable) {
                    // Handle failure
                }
            })
    }

    /**
     * [onComplete] permet à l'appelant d'enchaîner un POST juste après (changement de
     * réaction) : le serveur refuse un ajout tant que l'ancienne réaction existe encore
     * ("User can only react once"), donc on ne peut pas tirer delete/add en parallèle.
     */
    fun deleteReactToPost(groupId: Int,postId: Int, onComplete: (Boolean) -> Unit = {}){
        EntourageApplication.get().apiModule.groupRequest.deleteReactionGroupPost(groupId,postId).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {
                onComplete(response.isSuccessful)
            }
            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Timber.tag("GroupPresenter").d("onFailure: $t")
                onComplete(false)
            }
        })
    }

    fun getDefaultGroup() {
        EntourageApplication.get().apiModule.groupRequest.getDefautGroups()
            .enqueue(object : Callback<GroupWrapper> {
                override fun onResponse(
                    call: Call<GroupWrapper>,
                    response: Response<GroupWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { groupWrapper ->
                            getGroup.value = groupWrapper.group
                        }
                    } else {
                        Timber.e("getDefaultGroup: ${response.errorBody()?.string()}")
                    }
                }

                override fun onFailure(call: Call<GroupWrapper>, t: Throwable) {
                    Timber.e("getDefaultGroup onFailure: $t")
                }
            })
    }


    fun getReactDetails(groupId:Int, postId:Int){
        EntourageApplication.get().apiModule.groupRequest.getDetailsReactionGroupPost(groupId,postId).enqueue(object : Callback<CompleteReactionsResponse> {
            override fun onResponse(
                call: Call<CompleteReactionsResponse>,
                response: Response<CompleteReactionsResponse>
            ) {
                if (response.isSuccessful) {
                    response.body()?.let {
                        getMembersReactResponse.value = it
                    }
                }else{
                    Timber.e("getReactDetails: ${response.errorBody()?.string()}")
                }
            }
            override fun onFailure(call: Call<CompleteReactionsResponse>, t: Throwable) {
                Timber.e("getReactDetails: $t")
            }
        })
    }

    fun getGroup(id: Int) {
        //val fakeId = 999999999
        EntourageApplication.get().apiModule.groupRequest.getGroup(id)
            .enqueue(object : Callback<GroupWrapper> {
                override fun onResponse(
                    call: Call<GroupWrapper>,
                    response: Response<GroupWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { groupWrapper ->
                            getGroup.value = groupWrapper.group
                        }
                    }
                }

                override fun onFailure(call: Call<GroupWrapper>, t: Throwable) {
                }
            })
    }

    fun getInitialGroup() {
        EntourageApplication.get().apiModule.groupRequest.getGroupWithStringId("default")
            .enqueue(object : Callback<GroupWrapper> {
                override fun onResponse(
                    call: Call<GroupWrapper>,
                    response: Response<GroupWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { groupWrapper ->
                            getGroup.value = groupWrapper.group
                        }
                    }
                }

                override fun onFailure(call: Call<GroupWrapper>, t: Throwable) {
                }
            })
    }

    fun updateGroup(id: Int, userEdited: ArrayMap<String, Any>) {
        EntourageApplication.get().apiModule.groupRequest.updateGroup(id, userEdited)
            .enqueue(object : Callback<GroupWrapper> {
                override fun onResponse(
                    call: Call<GroupWrapper>,
                    response: Response<GroupWrapper>
                ) {
                    isGroupUpdated.value = response.isSuccessful && response.body()?.group != null
                }

                override fun onFailure(call: Call<GroupWrapper>, t: Throwable) {
                    isGroupUpdated.value = false
                }
            })
    }

    fun getAllGroups(page: Int, per: Int) {
        EntourageApplication.get().apiModule.groupRequest.getAllGroups(page, per)
            .enqueue(object : Callback<GroupsListWrapper> {
                override fun onResponse(
                    call: Call<GroupsListWrapper>,
                    response: Response<GroupsListWrapper>
                ) {
                    response.body()?.let { allGroupsWrapper ->
                        if (allGroupsWrapper.allGroups.size < groupPerPage) isLastPage = true
                        getAllGroups.value = allGroupsWrapper.allGroups
                    }
                }

                override fun onFailure(call: Call<GroupsListWrapper>, t: Throwable) {
                }
            })
    }

    fun getNationalGroups() {
        EntourageApplication.get().apiModule.groupRequest.getNationalGroups()
            .enqueue(object : Callback<GroupsListWrapper> {
                override fun onResponse(
                    call: Call<GroupsListWrapper>,
                    response: Response<GroupsListWrapper>
                ) {
                    if (response.isSuccessful) {
                        response.body()?.let { groupsWrapper ->
                            // Conserver la liste actuelle et mettre à jour les statuts
                            val currentGroups = getAllGroups.value ?: mutableListOf()
                            
                            // Mettre à jour les statuts des groupes existants
                            groupsWrapper.allGroups.forEach { newGroup ->
                                val existingIndex = currentGroups.indexOfFirst { it.id == newGroup.id }
                                if (existingIndex >= 0) {
                                    // Mettre à jour le statut member du groupe existant
                                    currentGroups[existingIndex].member = newGroup.member
                                } else {
                                    // Ajouter les nouveaux groupes
                                    currentGroups.add(newGroup)
                                }
                            }
                            
                            // Notifier les observateurs avec la liste mise à jour
                            getAllGroups.value = currentGroups
                        }
                    }
                }

                override fun onFailure(call: Call<GroupsListWrapper>, t: Throwable) {
                    Timber.e(t, "Failed to get national groups")
                }
            })
    }

    fun getGroupsSearch(searchTxt: String) {
        EntourageApplication.get().apiModule.groupRequest.getGroupsSearch(searchTxt)
            .enqueue(object : Callback<GroupsListWrapper> {
                override fun onResponse(
                    call: Call<GroupsListWrapper>,
                    response: Response<GroupsListWrapper>
                ) {
                    response.body()?.let { allGroupsWrapper ->
                        getAllGroupSearch.value = allGroupsWrapper.allGroups
                    }
                }

                override fun onFailure(call: Call<GroupsListWrapper>, t: Throwable) {
                }
            })
    }

    /**
     * @param trackLastPage true pour la liste paginée « Mes groupes » (MyGroupsListFragment) ; false quand
     * l'appel charge « mes groupes » d'un bloc à côté de « tous les groupes » (GroupsFragment), pour ne pas
     * marquer à tort la dernière page de la liste principale.
     */
    fun getMyGroups(page: Int, per: Int, userId: Int, trackLastPage: Boolean = true) {
        EntourageApplication.get().apiModule.groupRequest.getMyGroups(userId, page, per)
            .enqueue(object : Callback<GroupsListWrapper> {
                override fun onResponse(
                    call: Call<GroupsListWrapper>,
                    response: Response<GroupsListWrapper>
                ) {
                    response.body()?.let { allGroupsWrapper ->
                        if (trackLastPage && allGroupsWrapper.allGroups.size < per) isLastPage = true
                        getAllMyGroups.value = allGroupsWrapper.allGroups
                    }
                }

                override fun onFailure(call: Call<GroupsListWrapper>, t: Throwable) {
                }
            })
    }


    fun joinGroup(groupId: Int) {
        EntourageApplication.get().apiModule.groupRequest.joinGroup(groupId)
            .enqueue(object : Callback<EntourageUserResponse> {
                override fun onResponse(
                    call: Call<EntourageUserResponse>,
                    response: Response<EntourageUserResponse>
                ) {
                    hasUserJoinedGroup.value =
                        response.isSuccessful && response.body()?.user != null
                    RefreshController.shouldRefreshFragment =
                        response.isSuccessful && response.body()?.user != null
                }

                override fun onFailure(call: Call<EntourageUserResponse>, t: Throwable) {
                    hasUserJoinedGroup.value = false
                }
            })
    }

    fun leaveGroup(groupId: Int) {
        EntourageApplication.get().apiModule.groupRequest.leaveGroup(groupId)
            .enqueue(object : Callback<EntourageUserResponse> {
                override fun onResponse(
                    call: Call<EntourageUserResponse>,
                    response: Response<EntourageUserResponse>
                ) {
                    hasUserLeftGroup.value =
                        response.isSuccessful && response.body()?.user != null
                    RefreshController.shouldRefreshFragment =
                        response.isSuccessful && response.body()?.user != null

                }

                override fun onFailure(call: Call<EntourageUserResponse>, t: Throwable) {
                    hasUserLeftGroup.value = false
                }
            })
    }

    fun getGroupMembers(groupId: Int) {
        EntourageApplication.get().apiModule.groupRequest.getMembers(groupId)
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

    fun getGroupPosts(groupId: Int, page:Int, per: Int) {
        EntourageApplication.get().apiModule.groupRequest.getGroupPosts(groupId,page,per)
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
                    Timber.tag("wtf").wtf("error $t")

                }
            })
    }

    fun getPostComments(groupId: Int, postId: Int) {
        EntourageApplication.get().apiModule.groupRequest.getPostComments(groupId, postId)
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

    fun getGroupMembersSearch(searchTxt: String) {
        val listTmp: MutableList<EntourageUser> = mutableListOf()
        getMembers.value?.forEach {
            if (it.displayName?.lowercase()?.contains(searchTxt.lowercase()) == true) {
                listTmp.add(it)
            }
        }
        getMembersSearch.value = listTmp
    }

    fun addPost(message: String?, file: File, groupId: Int) {
        if (isSendingCreatePost) return
        isSendingCreatePost = true
        val request = RequestContent("image/jpeg")
        EntourageApplication.get().apiModule.groupRequest.prepareAddPost(groupId, request)
            .enqueue(object : Callback<PrepareAddPostResponse> {
                override fun onResponse(
                    call: Call<PrepareAddPostResponse>,
                    response: Response<PrepareAddPostResponse>
                ) {
                    if (response.isSuccessful) {
                        val presignedUrl = response.body()?.presignedUrl
                        val uploadKey = response.body()?.uploadKey
                        presignedUrl?.let {
                            uploadFile(groupId, file, presignedUrl, uploadKey, message)
                        } ?: run { isSendingCreatePost = false }
                    }
                    else {
                        isSendingCreatePost = false
                    }
                }

                override fun onFailure(call: Call<PrepareAddPostResponse>, t: Throwable) {
                    hasUserLeftGroup.value = false
                    isSendingCreatePost = false
                }
            })
    }

    fun uploadFile(
        groupId: Int,
        file: File,
        presignedUrl: String,
        uploadKey: String?,
        message: String?
    ) {
        val client: OkHttpClient = EntourageApplication.get().apiModule.okHttpClient
        val requestBody = file.asRequestBody("image/jpeg".toMediaTypeOrNull())
        val request = Request.Builder()
            .url(presignedUrl)
            .put(requestBody)
            .build()
        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                Timber.e("response ${e.message}")
                isSendingCreatePost = false
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val messageChat = ArrayMap<String, Any>()
                messageChat["image_url"] = uploadKey
                if (!message.isNullOrBlank() && !message.isNullOrEmpty())
                    messageChat["content"] = message
                val chatMessage = ArrayMap<String, Any>()
                chatMessage["chat_message"] = messageChat
                isSendingCreatePost = false
                addPost(groupId, chatMessage)
            }
        })
    }

    fun searchGroupMembers(groupId: Int, query: String) {
        EntourageApplication.get().apiModule.groupRequest.searchGroupMembers(groupId, query)
            .enqueue(object : Callback<MembersWrapper> {
                override fun onResponse(
                    call: Call<MembersWrapper>,
                    response: Response<MembersWrapper>
                ) {
                    if (response.isSuccessful) {
                        // On publie la liste retournée par l'API
                        getMembersSearch.value = response.body()?.users ?: mutableListOf()
                    } else {
                        // En cas d'erreur HTTP, on renvoie une liste vide
                        getMembersSearch.value = mutableListOf()
                    }
                }

                override fun onFailure(call: Call<MembersWrapper>, t: Throwable) {
                    // En cas d'erreur réseau/exception
                    getMembersSearch.value = mutableListOf()
                }
            })
    }

    fun addPost(groupId: Int, params: ArrayMap<String, Any>) {
        var id = groupId
        if (id == -1 && CreatePostGroupActivity.idGroupForPost != null){
            id = CreatePostGroupActivity.idGroupForPost!!

        }
        if (isSendingCreatePost) return
        isSendingCreatePost = true
        EntourageApplication.get().apiModule.groupRequest.addPost(id, params)
            .enqueue(object : Callback<PostWrapper> {
                override fun onResponse(
                    call: Call<PostWrapper>,
                    response: Response<PostWrapper>
                ) {
                    hasPost.value = response.isSuccessful
                }

                override fun onFailure(call: Call<PostWrapper>, t: Throwable) {
                    // Peut être une vraie panne réseau, mais aussi une exception Retrofit/Gson
                    // levée pendant la désérialisation d'une réponse pourtant réussie (HTTP 200)
                    // — auquel cas l'appel a bien fonctionné côté back mais l'app le traite à
                    // tort comme un échec. Logué en détail pour distinguer les deux cas (cf.
                    // signalement "publication créée mais écran resté bloqué").
                    Timber.e(t, "GroupPresenter.addPost: onFailure (network error OR response parsing exception)")
                    hasPost.value = false
                    isSendingCreatePost = false
                    CreatePostGroupActivity.idGroupForPost = null
                }
            })
    }

    fun addComment(groupId: Int, comment: Post?) {
        val messageChat = ArrayMap<String, Any>()
        messageChat["content"] = comment?.content
        messageChat["parent_id"] = comment?.postId.toString()
        val chatMessage = ArrayMap<String, Any>()
        chatMessage["chat_message"] = messageChat
        EntourageApplication.get().apiModule.groupRequest.addPost(groupId, chatMessage)
            .enqueue(object : Callback<PostWrapper> {
                override fun onResponse(
                    call: Call<PostWrapper>,
                    response: Response<PostWrapper>
                ) {
                    commentPosted.value = response.body()?.post
                }

                override fun onFailure(call: Call<PostWrapper>, t: Throwable) {
                    // cf. addPost ci-dessus : peut être un vrai échec réseau, ou une exception
                    // de désérialisation Retrofit/Gson sur une réponse pourtant réussie (HTTP
                    // 201) — auquel cas "Erreur de publication, réessayez" s'affiche à tort, ET
                    // en double puisque le commentaire arrive quand même par le websocket
                    // (chat_message_created n'est pas filtré pour l'auteur). Une IOException est
                    // un vrai échec réseau ; toute autre exception ici ne peut venir que de la
                    // désérialisation d'une réponse pourtant reçue — pas la peine d'afficher
                    // l'échec, le websocket se charge d'insérer le message confirmé.
                    Timber.e(t, "GroupPresenter.addComment: onFailure (network error OR response parsing exception)")
                    if (t is java.io.IOException) {
                        commentPosted.value = null
                    }
                }
            })
    }

    /** Mode édition d'une publication avec nouvelle photo : upload S3 puis PATCH (content + image_url). */
    fun updatePostWithImage(groupId: Int, postId: Int, file: File, newContent: String) {
        val request = RequestContent("image/jpeg")
        EntourageApplication.get().apiModule.groupRequest.prepareAddPost(groupId, request)
            .enqueue(object : Callback<PrepareAddPostResponse> {
                override fun onResponse(call: Call<PrepareAddPostResponse>, response: Response<PrepareAddPostResponse>) {
                    val presignedUrl = response.body()?.presignedUrl
                    val uploadKey = response.body()?.uploadKey
                    if (!response.isSuccessful || presignedUrl == null || uploadKey == null) {
                        messageUpdated.value = null
                        return
                    }
                    val client: OkHttpClient = EntourageApplication.get().apiModule.okHttpClient
                    val upload = Request.Builder()
                        .url(presignedUrl)
                        .put(file.asRequestBody("image/jpeg".toMediaTypeOrNull()))
                        .build()
                    client.newCall(upload).enqueue(object : okhttp3.Callback {
                        override fun onFailure(call: okhttp3.Call, e: IOException) {
                            Timber.e("updatePostWithImage upload failed: ${e.message}")
                            messageUpdated.postValue(null)
                        }

                        override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                            val ok = response.isSuccessful
                            response.close()
                            if (ok) updatePost(groupId, postId, newContent, uploadKey)
                            else messageUpdated.postValue(null)
                        }
                    })
                }

                override fun onFailure(call: Call<PrepareAddPostResponse>, t: Throwable) {
                    messageUpdated.value = null
                }
            })
    }

    fun updatePost(groupId: Int, postId: Int, newContent: String, imageKey: String? = null) {
        val params = ArrayMap<String, Any>()
        params["content"] = newContent
        imageKey?.let { params["image_url"] = it }
        EntourageApplication.get().apiModule.groupRequest.updatePost(groupId, postId, params)
            .enqueue(object : Callback<PostWrapper> {
                override fun onResponse(call: Call<PostWrapper>, response: Response<PostWrapper>) {
                    messageUpdated.value = withFreshEditedContent(response.body()?.post, newContent)
                }

                override fun onFailure(call: Call<PostWrapper>, t: Throwable) {
                    Timber.e(t, "GroupPresenter.updatePost: onFailure (network error OR response parsing exception)")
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

    fun sendReport(
        groupId: Int,
        reason: String,
        selectedSignalsIdList: MutableList<String>
    ) {
        EntourageApplication.get().apiModule.groupRequest.reportGroup(
            groupId,
            ReportWrapper(Report(reason, selectedSignalsIdList))
        ).enqueue(object :
            Callback<ResponseBody> {
            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                isGroupReported.value = false
            }

            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {
                isGroupReported.value = response.isSuccessful
            }
        })
    }

    fun sendReportPost(
        groupId: Int,
        postId: Int,
        reason: String,
        selectedSignalsIdList: MutableList<String>
    ) {

        EntourageApplication.get().apiModule.groupRequest.reportPost(
            groupId,
            postId,
            ReportWrapper(Report(reason, selectedSignalsIdList))
        ).enqueue(object :
            Callback<ResponseBody> {
            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                isPostReported.value = false
            }

            override fun onResponse(
                call: Call<ResponseBody>,
                response: Response<ResponseBody>
            ) {
                isPostReported.value = response.isSuccessful
            }
        })
    }

    fun deletedGroupPost(groupId: Int, postId: Int) {
        EntourageApplication.get().apiModule.groupRequest.deletePost(groupId, postId)
            .enqueue(object : Callback<ResponseBody> {
                override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                    Timber.e("Failed to delete post: ${t.message}")
                    isPostDeleted.value = false
                }
                override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                    Timber.d("Post deleted successfully")
                    isPostDeleted.value = response.isSuccessful
                }
            })
    }

    fun getGroupEvents(groupId: Int) {
        EntourageApplication.get().apiModule.groupRequest.getGroupEvents(groupId)
            .enqueue(object : Callback<EventsListWrapper> {
                override fun onResponse(
                    call: Call<EventsListWrapper>,
                    response: Response<EventsListWrapper>
                ) {
                    response.body()?.let { allEventsWrapper ->
                        getAllEvents.value = allEventsWrapper.allEvents
                    }
                }
                override fun onFailure(call: Call<EventsListWrapper>, t: Throwable) {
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

    fun getCurrentParentPost(eventId: Int, postId: Int) {
        EntourageApplication.get().apiModule.groupRequest.getPostDetail(eventId,postId,"high")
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

    // "Tous les groupes" et "Mes groupes" renvoient le même groupe si l'utilisateur en est membre :
    // on n'ajoute que les groupes pas encore présents dans les résultats.
    private fun appendSearchResults(newGroups: List<Group>) {
        val currentList = groupSearch.value ?: mutableListOf()
        val knownIds = currentList.mapNotNullTo(HashSet()) { it.id }
        newGroups.forEach { group ->
            if (group.id == null || knownIds.add(group.id!!)) currentList.add(group)
        }
        groupSearch.value = currentList
    }

    fun getAllGroupsWithSearchQuery(query: String, page: Int, per: Int) {
        EntourageApplication.get().apiModule.groupRequest.getAllGroupsWithSearchQuery(query, page, per)
            .enqueue(object : Callback<GroupsListWrapper> {
                override fun onResponse(call: Call<GroupsListWrapper>, response: Response<GroupsListWrapper>) {
                    response.body()?.let { allGroupsWrapper ->
                        appendSearchResults(allGroupsWrapper.allGroups)
                        if (allGroupsWrapper.allGroups.size < per) isLastPageSearch = true
                    }
                }

                override fun onFailure(call: Call<GroupsListWrapper>, t: Throwable) {
                    // Gérer l'échec
                }
            })
    }

    fun getMyGroupsWithSearchQuery(userId: Int, query: String, page: Int, per: Int) {
        EntourageApplication.get().apiModule.groupRequest.getMyGroupsWithSearchQuery(userId, query, page, per)
            .enqueue(object : Callback<GroupsListWrapper> {
                override fun onResponse(call: Call<GroupsListWrapper>, response: Response<GroupsListWrapper>) {
                    response.body()?.let { allGroupsWrapper ->
                        appendSearchResults(allGroupsWrapper.allGroups)
                        if (allGroupsWrapper.allGroups.size < per) isLastPageSearch = true
                    }
                }

                override fun onFailure(call: Call<GroupsListWrapper>, t: Throwable) {
                    // Gérer l'échec
                }
            })
    }

    override fun onCleared() {
        super.onCleared()
        // Insérez ici le code de nettoyage
    }

    fun resetMembersPaging() {
        currentMembersPage = 1
        isLastMembersPage  = false
        pagedMembers.value = mutableListOf()
    }

    fun loadGroupMembers(groupId: Int) {
        if (isLoadingMembers || isLastMembersPage) return
        isLoadingMembers = true

        EntourageApplication.get()
            .apiModule
            .groupRequest
            .getMembers(groupId, currentMembersPage, MEMBERS_PER_PAGE)
            .enqueue(object : Callback<MembersWrapper> {

                override fun onResponse(
                    call:   Call<MembersWrapper>,
                    resp:   Response<MembersWrapper>
                ) {
                    isLoadingMembers = false
                    if (resp.isSuccessful) {
                        val newData = resp.body()?.users ?: mutableListOf()
                        if (newData.size < MEMBERS_PER_PAGE) isLastMembersPage = true
                        currentMembersPage++

                        // fusionne l’ancienne liste avec la nouvelle
                        val merged = pagedMembers.value ?: mutableListOf()
                        merged.addAll(newData)
                        pagedMembers.value = merged
                    }
                }

                override fun onFailure(call: Call<MembersWrapper>, t: Throwable) {
                    isLoadingMembers = false
                }
            })
    }
}
