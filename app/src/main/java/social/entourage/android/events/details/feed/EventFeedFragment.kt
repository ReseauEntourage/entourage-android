package social.entourage.android.events.details.feed

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.content.ContextCompat.getColor
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResultListener
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import com.google.android.flexbox.FlexDirection
import com.google.android.flexbox.FlexboxLayoutManager
import com.google.android.flexbox.JustifyContent
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.play.core.review.ReviewManagerFactory
import social.entourage.android.BuildConfig
import social.entourage.android.EntourageApplication
import social.entourage.android.R
import social.entourage.android.api.MetaDataRepository
import social.entourage.android.api.model.Conversation
import social.entourage.android.api.model.EntourageUser
import social.entourage.android.api.model.Events
import social.entourage.android.api.model.Post
import social.entourage.android.api.model.Status
import social.entourage.android.api.model.Survey
import social.entourage.android.api.model.Tags
import social.entourage.android.comment.ReactionInterface
import social.entourage.android.comment.SurveyInteractionListener
import social.entourage.android.databinding.FragmentFeedEventBinding
import social.entourage.android.discussions.DetailConversationActivity
import social.entourage.android.discussions.DiscussionsPresenter
import social.entourage.android.events.joined.EventJoinedActivity
import social.entourage.android.events.details.EventDetailBlocks
import social.entourage.android.events.details.EventDetailVisibility
import social.entourage.android.events.details.EventViewerRole
import social.entourage.android.events.sheets.EventSheet
import social.entourage.android.events.details.PrivateConversationLauncher
import social.entourage.android.events.sheets.EventSheetActivity
import social.entourage.android.events.sheets.EventSheetCatalog
import social.entourage.android.events.EventsPresenter
import social.entourage.android.groups.details.feed.CallbackReportFragment
import social.entourage.android.groups.details.feed.GroupMembersPhotosAdapter
import social.entourage.android.groups.details.members.MembersType
import social.entourage.android.home.HomeState
import social.entourage.android.language.LanguageManager
import social.entourage.android.members.MembersActivity
import social.entourage.android.profile.association.AssociationProfileActivity
import social.entourage.android.profile.myProfile.InterestsAdapter
import social.entourage.android.survey.ResponseSurveyActivity
import social.entourage.android.survey.SurveyPresenter
import social.entourage.android.tools.log.AnalyticsEvents
import social.entourage.android.tools.updatePaddingBottomForEdgeToEdge
import social.entourage.android.tools.updatePaddingTopForEdgeToEdge
import social.entourage.android.tools.utils.Const
import social.entourage.android.tools.utils.CustomAlertDialog
import social.entourage.android.tools.utils.Utils
import social.entourage.android.tools.utils.Utils.enableCopyOnLongClick
import social.entourage.android.tools.utils.VibrationUtil
import social.entourage.android.tools.utils.overrideTransitionCompat
import social.entourage.android.tools.utils.px
import social.entourage.android.tools.utils.underline
import social.entourage.android.ui.ActionSheetFragment
import timber.log.Timber
import java.text.SimpleDateFormat
import java.util.Calendar
import kotlin.math.abs

class EventFeedFragment : Fragment(), CallbackReportFragment, ReactionInterface,
    SurveyInteractionListener, OnMapReadyCallback {

    private var initialSwipeTopMargin: Int = 0
    private var _binding: FragmentFeedEventBinding? = null
    val binding: FragmentFeedEventBinding get() = _binding!!

    private val eventPresenter: EventsPresenter by lazy { EventsPresenter() }
    private val surveyPresenter: SurveyPresenter by lazy { SurveyPresenter() }
    private val discussionsPresenter: DiscussionsPresenter by lazy { DiscussionsPresenter() }
    private var interestsList: ArrayList<String> = ArrayList()
    private var eventId = Const.DEFAULT_VALUE
    private var event: Events? = null
    private var myId: Int? = null
    private val args: EventFeedFragmentArgs by navArgs()
    private var shouldShowPopUp = true

    private val joinedLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) goDiscussion()
    }
    private var mMap: GoogleMap? = null
    private var iAmOrganiser = false
    private val activityResultLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }
    private var signable = false
    private var isUnregisteringFromBanner = false
    private val registrationStatus = mutableStateOf(RegistrationStatusState.HIDDEN)
    private val isUnregisterSheetVisible = mutableStateOf(false)
    private val canUnregisterFromBanner = mutableStateOf(true)

    private var memberList: MutableList<EntourageUser> = mutableListOf()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFeedEventBinding.inflate(inflater, container, false)
        updatePaddingTopForEdgeToEdge(binding.header)
        updatePaddingBottomForEdgeToEdge(binding.layoutJoin)
        reduceButtonSizeImage()
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        eventId = args.eventID
        myId = EntourageApplication.me(activity)?.id
        eventPresenter.getEvent.observe(viewLifecycleOwner, ::handleResponseGetEvent)
        eventPresenter.getEventFailed.observe(viewLifecycleOwner, ::handleEventLoadFailure)
        binding.loadErrorRetry.setOnClickListener {
            binding.loadError.isVisible = false
            binding.progressBar.isVisible = true
            eventPresenter.getEvent(eventId.toString())
        }
        eventPresenter.isEventReported.observe(requireActivity(), ::handleDeletedResponse)
        eventPresenter.hasUserLeftEvent.observe(requireActivity(),::handleLeaveResponse)
        eventPresenter.eventCanceled.observe(requireActivity(),::handleCanceledResponse)
        eventPresenter.isUserParticipating.observe(viewLifecycleOwner, ::handleParticipateResponse)
        surveyPresenter.isSurveyVoted.observe(requireActivity(), ::handleSurveyPostResponse)
        eventPresenter.getMembers.observe(viewLifecycleOwner, ::handleResponseGetMembers)
        discussionsPresenter.newConversation.observe(viewLifecycleOwner, ::handleOrganizerConversation)
        getPrincipalMember()
        handleSettingsButton()
        handleMembersButton()
        fragmentResult()
        handleBackButton()
        handleAboutButton()
        handleParticipateButton()
        handleRegisteredBanner()
        handlePartnerClick()
        onFragmentResult()
        openLink()
        AnalyticsEvents.logEvent(AnalyticsEvents.Event_detail_main)
        binding.mapView.onCreate(savedInstanceState)
        binding.mapView.getMapAsync(this)
    }
    override fun onStart() {
        super.onStart()
        binding.mapView.onStart()
    }



    fun reduceButtonSizeImage(){
        // Les anciens boutons ont été supprimés (bigBtnShare, btnAddCalendar)
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    /** Échec du chargement : écran d'erreur avec « Réessayer » tant qu'aucun événement n'a pu être affiché (sinon la page reste telle quelle). */
    private fun handleEventLoadFailure(failed: Boolean?) {
        if (failed != true || event != null) return
        binding.progressBar.isVisible = false
        binding.loadError.isVisible = true
    }

    private fun handleResponseGetEvent(getEvent: Events?) {
        getEvent?.let {
            binding.loadError.isVisible = false
            event = it
            processEventRoles(it)
            updateView()
            checkAddToAgenda(it)
        }
        binding.progressBar.visibility = View.GONE
        handleImageViewAnimation()
        setupEventMap()
        updateDiscussionVisibility()
    }

    private fun processEventRoles(it: Events) {
        if(event?.author?.userID == EntourageApplication.get().me()?.id){
            iAmOrganiser = true
        }
        if(it.signable != null){
            signable = it.signable
            ActionSheetFragment.isSignable = signable
        }
    }

    private fun checkAddToAgenda(it: Events) {
        if(shouldAddToAgenda){
            val startMillis: Long = Calendar.getInstance().run {
                time = it.metadata?.startsAt ?: time
                timeInMillis
            }
            val endMillis: Long = Calendar.getInstance().run {
                time = it.metadata?.endsAt ?: time
                timeInMillis
            }
            val intent = Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                .putExtra(CalendarContract.Events.TITLE, it.title)
                .putExtra(
                    CalendarContract.Events.EVENT_LOCATION,
                    it.metadata?.displayAddress
                )
                .putExtra(
                    CalendarContract.Events.AVAILABILITY,
                    CalendarContract.Events.AVAILABILITY_BUSY
                )
            try {
                requireContext().startActivity(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                // Aucune application agenda installée sur l'appareil
                Toast.makeText(requireContext(), R.string.error_generic, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun setupEventMap() {
        val latitude = event?.location?.latitude ?: 0.0
        val longitude = event?.location?.longitude ?: 0.0
        if(latitude == 0.0 && longitude == 0.0){
            binding.mapView.visibility = View.GONE
        } else {
            binding.mapView.visibility = View.VISIBLE
            val latLng = LatLng(latitude, longitude)
            // Mise à jour de la carte
            mMap?.apply {
                clear() // Optionnel, pour effacer les anciens marqueurs
                addMarker(MarkerOptions().position(latLng))
                val cameraPosition = CameraPosition.Builder()
                    .target(latLng)
                    .zoom(ZOOM)
                    .build()
                animateCamera(CameraUpdateFactory.newCameraPosition(cameraPosition))
            }
        }
    }

    private fun updateDiscussionVisibility() {
        if(event?.member == true) {
            binding.discussionBox.visibility = View.VISIBLE
        }else{
            binding.discussionBox.visibility = View.GONE
        }
    }

    private fun handleImageViewAnimation() {
        binding.appBar.addOnOffsetChangedListener { appBarLayout, verticalOffset ->
            val res: Float =abs(verticalOffset).toFloat() / appBarLayout.totalScrollRange
            binding.toolbarLayout.alpha = 1f - res
            binding.eventImageToolbar.alpha = res
            binding.eventNameToolbar.alpha = res
            binding.eventImage.alpha = 1f - res
            //change topmargin when collapsing and no image is shown
            val lp = binding.swipeRefresh.layoutParams as ViewGroup.MarginLayoutParams
            if (res != 0F) {
                lp.topMargin = 0
            } else {
                lp.topMargin = initialSwipeTopMargin
            }
            binding.swipeRefresh.layoutParams = lp
        }
    }

    @SuppressLint("StringFormatInvalid")
    private fun openGoogleMaps() {
        if (event?.online != true) {
            binding.location.root.setOnClickListener {
                val geoUri =
                    String.format(getString(R.string.geoUri), event?.metadata?.displayAddress)
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(geoUri))
                startActivity(intent)
                requireActivity().overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
            }
        }
    }

    @SuppressLint("StringFormatMatches")
    private fun updateView() {
        MetaDataRepository.metaData.observe(requireActivity(), ::handleMetaData)
        setupEventHeader()
        setupEventDetails()
        setupEventDescription()
        setupEventImages()
        setupEventStatus()
        setupEventJoinButton()
        setupRegisteredBanner()
        setupParticipantBlocks()
        openGoogleMaps()
    }

    private fun setupEventHeader() {
        with(binding) {
            eventName.text = event?.title
            eventNameToolbar.text = event?.title
            val isReservedFemale = event?.metadata?.reserved_female == true
            val isEntourageEvent = event?.author?.communityRoles?.let {
                it.contains("Équipe Entourage") || it.contains("Animateur Entourage")
            } == true
            tvReservedFemale.isVisible = isReservedFemale
            tvTagEntourage.isVisible = isEntourageEvent
            layoutEventTags.isVisible = isReservedFemale || isEntourageEvent

            val membersCount = event?.membersCount ?: 0
            eventMembersNumberLocation.text = if (membersCount > 1) {
                String.format(getString(R.string.participant_number), membersCount.toString())
            } else {
                String.format(getString(R.string.participant_number_singular), membersCount.toString())
            }
            initializeMembersPhotos()
            initializeInterests()
        }
    }

    private fun setupEventDetails() {
        val locale = LanguageManager.getLocaleFromPreferences(requireContext())
        with(binding) {
            event?.metadata?.placeLimit?.let {
                placesLimit.root.isVisible = it != 0
                placesLimit.content.text = String.format(getString(R.string.places_numbers), it.toString())
            }

            event?.metadata?.startsAt?.let {
                dateStartsAt.content.text = Utils.formatEventDateForDisplay(it, requireContext())

                val timeFormat = SimpleDateFormat(context?.getString(R.string.feed_event_time), locale)
                val startTime = timeFormat.format(it)
                val endsAt = event?.metadata?.endsAt
                time.content.text = if (endsAt != null) {
                    val endTime = timeFormat.format(endsAt)
                    "$startTime - $endTime"
                } else {
                    startTime
                }
            }

            location.icon = AppCompatResources.getDrawable(
                requireContext(),
                if (event?.online == true) R.drawable.ic_web else R.drawable.ic_location
            )

            val locationContent = if (event?.online == true) event?.eventUrl else event?.metadata?.displayAddress
            locationContent?.let { location.content.underline(it) }

            event?.author?.partner?.name?.let { partnerName ->
                if (partnerName.isNotEmpty()) {
                    tvAssociation.text = String.format(getString(R.string.event_organisez_asso), partnerName)
                    tvAssociation.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun setupEventDescription() {
        with(binding) {
            eventDescription.enableCopyOnLongClick(requireContext())
            eventDescription.visibility = View.VISIBLE
            eventDescription.text = event?.descriptionTranslations?.translation ?: event?.description
        }
    }

    private fun setupEventImages() {
        val landscapeUrl = event?.metadata?.landscapeUrl
        val placeholder = R.drawable.illu_group

        with(binding) {
            Glide.with(requireActivity())
                .load(landscapeUrl ?: placeholder)
                .error(placeholder)
                .centerCrop()
                .into(eventImage)

            Glide.with(requireActivity())
                .load(landscapeUrl ?: placeholder)
                .error(placeholder)
                .transform(CenterCrop(), RoundedCorners(5.px))
                .into(eventImageToolbar)
        }
    }

    private fun setupEventStatus() {
        with(binding) {
            canceled.isVisible = event?.status == Status.CLOSED || event?.status == Status.CANCELLED
            if (event?.status == Status.CLOSED || event?.status == Status.CANCELLED) {
                eventName.setTextColor(getColor(requireContext(), R.color.grey))
                dateStartsAt.content.setTextColor(getColor(requireContext(), R.color.grey))
                dateStartsAt.icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_calendar_grey)
                time.content.setTextColor(getColor(requireContext(), R.color.grey))
                time.icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_time_grey)

                // EN-9334 : image grisée (désaturée + assombrie), comme sur la maquette.
                val grayscaleFilter = android.graphics.ColorMatrixColorFilter(
                    android.graphics.ColorMatrix().apply { setSaturation(0.4f) }
                )
                eventImage.colorFilter = grayscaleFilter
                eventImage.alpha = 0.7f
                eventImageToolbar.colorFilter = grayscaleFilter
                eventImageToolbar.alpha = 0.7f
            }
        }
    }

    private fun setupEventJoinButton() {
        with(binding.buttonJoin) {
            val isCancelled = event?.status == Status.CLOSED || event?.status == Status.CANCELLED
            if (isCancelled) {
                setBackgroundResource(R.drawable.shape_button_disabled_grey)
                setTextColor(getColor(requireContext(), R.color.grey))
                text = getString(R.string.event_canceled)
                isEnabled = false
                isClickable = false
            } else if (isFullForNewcomers()) {
                setBackgroundResource(R.drawable.shape_button_disabled_grey)
                setTextColor(getColor(requireContext(), R.color.grey))
                text = getString(R.string.event_full_button)
                isEnabled = false
                isClickable = false
            } else {
                setBackgroundResource(R.drawable.shape_button_v9_positive)
                setTextColor(getColor(requireContext(), R.color.white))
                isEnabled = true
                isClickable = true

                text = if (event?.member == true) {
                    if (iAmOrganiser) getString(R.string.event_cancel_button)
                    else getString(R.string.event_leave_button)
                } else {
                    getString(R.string.share_and_join_event)
                }
            }
            // Inscrit, événement passé : plus de « Quitter l'événement ».
            isVisible = isCancelled || currentBlocks().showsLeave
        }
    }

    /**
     * Blocs du parcours participant (improve-event-journey) : pastille « Écrire », « La garantie conviviale » et
     * « Bon à savoir ». Quels blocs, selon le rôle et la date : [EventDetailVisibility.blocks].
     */
    private fun currentBlocks(): EventDetailBlocks {
        val role = EventViewerRole.of(isMember = event?.member == true, isOrganizer = iAmOrganiser)
        return EventDetailVisibility.blocks(role = role, eventEnd = event?.metadata?.endsAt)
    }

    private fun setupParticipantBlocks() {
        val blocks = currentBlocks()
        val hasAuthor = event?.author?.userID != null
        with(binding) {
            tvWriteOrganizer.isVisible = blocks.showsWriteToOrganizer && hasAuthor
            tvWriteOrganizer.contentDescription = getString(R.string.event_detail_write_a11y, organizerShortName())
            tvWriteOrganizer.setOnClickListener { writeToOrganizer() }

            guaranteeBlock.isVisible = blocks.showsWelcomeGuarantee
            if (blocks.showsWelcomeGuarantee) {
                guaranteeBlock.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                guaranteeBlock.setContent {
                    EventGuaranteeBlock(
                        showsContactOrganizer = blocks.showsContactOrganizer && hasAuthor,
                        onFirstTimeLinkClick = { openSheet(EventSheetCatalog.HOW_IT_WORKS) },
                        onContactOrganizerClick = { writeToOrganizer() },
                    )
                }
            }

            beforeBlock.isVisible = blocks.showsBeforeTheEvent
            if (blocks.showsBeforeTheEvent) {
                beforeBlock.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                beforeBlock.setContent {
                    EventBeforeTheEventBlock(
                        hostName = event?.author?.userName,
                        hostAvatarUrl = event?.author?.avatarURLAsString,
                        showsContactOrganizer = blocks.showsContactOrganizer && hasAuthor,
                        onIntroClick = { goDiscussion() },
                        onContactOrganizerClick = { writeToOrganizer() },
                    )
                }
            }

            goodToKnowBlock.isVisible = blocks.showsGoodToKnow
            if (blocks.showsGoodToKnow) {
                goodToKnowBlock.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                goodToKnowBlock.setContent {
                    EventGoodToKnowBlock(onSheetClick = { sheet: EventSheet -> openSheet(sheet.id) })
                }
            }
        }
    }

    /** Nom de l'organisateur tel que l'API le donne (« Prénom N. ») : celui de la liste des membres, à défaut vide. */
    private fun organizerShortName(): String =
        memberList.firstOrNull { it.id.toInt() == event?.author?.userID }?.displayName.orEmpty()

    /** « Écrire » / « Contacter l'organisateur » : conversation privée avec l'organisateur (créée si besoin, appel idempotent). */
    private fun writeToOrganizer() {
        val authorId = event?.author?.userID ?: return
        discussionsPresenter.createOrGetConversation(authorId.toString())
    }

    private fun handleOrganizerConversation(conversation: Conversation?) {
        if (!isAdded) return
        conversation?.let { PrivateConversationLauncher.open(requireContext(), it) }
    }

    /** Ouvre une fiche « Bon à savoir » (écran des fiches : tâche 5.4). */
    private fun openSheet(sheetId: String) {
        EventSheetActivity.open(requireContext(), sheetId)
    }

    /** Inscrit (et pas organisateur) : bandeau. Sinon rien, sauf le toast « inscription annulée » qui reste jusqu'à sa fermeture. */
    private fun setupRegisteredBanner() {
        canUnregisterFromBanner.value = currentBlocks().showsLeave
        registrationStatus.value = when {
            event?.member == true && !iAmOrganiser -> RegistrationStatusState.REGISTERED
            registrationStatus.value == RegistrationStatusState.CANCELLED -> RegistrationStatusState.CANCELLED
            else -> RegistrationStatusState.HIDDEN
        }
    }

    private fun handleRegisteredBanner() {
        binding.registeredBanner.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        binding.registeredBanner.setContent {
            // Accord « inscrit / inscrite / inscrit·e » selon le genre du profil connecté
            val wording = registrationWordingFor(EntourageApplication.me(requireContext())?.gender)
            EventRegistrationStatus(
                state = registrationStatus.value,
                wording = wording,
                canUnregister = canUnregisterFromBanner.value,
                onUnregisterClick = { isUnregisterSheetVisible.value = true },
                onToastDismiss = { registrationStatus.value = RegistrationStatusState.HIDDEN },
            )
            if (isUnregisterSheetVisible.value) {
                UnregisterEventSheet(
                    wording = wording,
                    onConfirm = {
                        isUnregisterSheetVisible.value = false
                        isUnregisteringFromBanner = true
                        eventPresenter.leaveEvent(eventId)
                    },
                    onStay = { isUnregisterSheetVisible.value = false },
                )
            }
        }
    }

    private fun handleBackButton() {
        binding.iconBack.setOnClickListener {
            requireActivity().finish()
        }
    }

    private fun handleCanceledResponse(isCanceled: Boolean) {
        if (isCanceled) {
            requireActivity().finish()
        }
    }

    private fun handlePartnerClick() {
        binding.tvAssociation.setOnClickListener {
            // On récupère l'ID du partenaire depuis l'auteur de l'événement
            event?.author?.partner?.id?.let { partnerId ->
                val intent = Intent(requireContext(), AssociationProfileActivity::class.java).apply {
                    // On passe l'ID en extra (conversion Long vers Int car le presenter l'attend)
                    putExtra(Const.PARTNER_ID, partnerId.toInt())
                }
                startActivity(intent)
                // Animation optionnelle pour correspondre au style de l'app
                requireActivity().overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
            }
        }
    }

    @SuppressLint("StringFormatInvalid")
    private fun openMap() {
        val geoUri =
            String.format(getString(R.string.geoUri), event?.metadata?.displayAddress)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(geoUri))
        activityResultLauncher.launch(intent)
    }

    private fun openLink() {
        binding.location.root.setOnClickListener {
            if (event?.online != true) {
                openMap()
            } else {
                var url = event?.eventUrl
                url?.let {
                    url = Utils.checkUrlWithHttps(it)
                    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    activityResultLauncher.launch(browserIntent)
                }
            }
        }
    }

    private fun showToast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }

    private fun handleDeletedResponse(success: Boolean) {
        if(isAdded){
            if (success){
                showToast(getString(R.string.delete_success_send))
            }else{
                showToast(getString(R.string.delete_error_send_failed))
            }
        }
    }

    private fun handleSurveyPostResponse(success: Boolean) {
        if(isAdded && !success){
            showToast(getString(R.string.entourage_report_error_send_failed))
        }
    }

    private fun fragmentResult() {
        setFragmentResultListener(Const.REQUEST_KEY_SHOULD_REFRESH) { _, bundle ->
            val shouldRefresh = bundle.getBoolean(Const.SHOULD_REFRESH)
            if (shouldRefresh) eventPresenter.getEvent(eventId.toString())
        }
    }

    private fun handleSettingsButton() {
        if (!isAdded) return

        binding.iconSettings.setOnClickListener {
            // droits : organisateur / animateur (selon tes règles existantes)
            val canManageParticipants = HomeState.signablePermission && event?.signable == true

            // infos d’entête pour la sheet
            val title = event?.title
            val participants = event?.membersCount ?: 0
            val address = event?.metadata?.displayAddress

            // NEW : droit de modification envoyé par le back
            val canEditEvent = event?.manageableByCurrentUser == true

            // Si l’objet Events est dispo → édition directe via EVENT_UI
            val sheet = event?.let { ev ->
                ActionSheetFragment.newEvent(
                    event = ev,
                    conversationId = 0,
                    canManageParticipants = canManageParticipants,
                    fromEventFeed = true,
                    isEventCreator = iAmOrganiser,
                    canEditEvent = canEditEvent,
                    canLeaveEvent = currentBlocks().showsLeave
                )
            } ?: run {
                // Sinon, fallback avec l’ID et forceShowEdit
                ActionSheetFragment.newEvent(
                    eventId = eventId,
                    conversationId = 0,
                    canManageParticipants = canManageParticipants,
                    eventTitle = title,
                    participantsCount = participants,
                    eventAddress = address,
                    forceShowEdit = true,
                    fromEventFeed = true,
                    isEventCreator = iAmOrganiser,
                    canEditEvent = canEditEvent,
                    canLeaveEvent = currentBlocks().showsLeave
                )
            }

            sheet.show(parentFragmentManager, "ActionSheetEvent")
        }
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
        eventPresenter.getEvent(eventId.toString())

    }

    private fun handleAboutButton() {
        binding.dateStartsAt.root.setOnClickListener {
            AnalyticsEvents.logEvent(AnalyticsEvents.add_to_calendar_yes_clicked)
            shouldAddToAgenda = false
            val startMillis: Long = Calendar.getInstance().run {
                time = event?.metadata?.startsAt ?: time
                timeInMillis
            }
            val endMillis: Long = Calendar.getInstance().run {
                time = event?.metadata?.endsAt ?: time
                timeInMillis
            }
            val intent = Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                .putExtra(CalendarContract.Events.TITLE, event?.title)
                .putExtra(
                    CalendarContract.Events.EVENT_LOCATION,
                    event?.metadata?.displayAddress
                )
                .putExtra(
                    CalendarContract.Events.AVAILABILITY,
                    CalendarContract.Events.AVAILABILITY_BUSY
                )
            try {
                requireContext().startActivity(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                // Aucune application agenda installée sur l'appareil
                Toast.makeText(requireContext(), R.string.error_generic, Toast.LENGTH_SHORT).show()
            }
        }

        binding.iconShare.setOnClickListener {
            AnalyticsEvents.logEvent(AnalyticsEvents.EVENT_SHARED)
            val shareTitle = getString(R.string.share_title_event)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareTitle + "\n" + event?.title + ": " + "\n" + createShareUrl())
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.entourage_share_intent_title)))
        }

        binding.discussionBox.setOnClickListener {
            goDiscussion()
        }
    }

    private fun createShareUrl():String{
        val deepLinksHostName = BuildConfig.DEEP_LINKS_URL
        return """https://$deepLinksHostName/app/outings/${event?.uuid_v2}"""
    }

    private fun getPrincipalMember(){
        eventPresenter.getEventMembers(eventId)

    }

    private fun handleResponseGetMembers(allMembers: MutableList<EntourageUser>?) {
        if (allMembers != null) {
            this.memberList.clear()
            this.memberList.addAll(allMembers)
            var numberOrganizer = 0
            var nameOrganizers = ""
            for(member in allMembers){

                if(member.groupRole == "organizer"){
                    numberOrganizer += 1
                    if(numberOrganizer < 3){
                        nameOrganizers += ", " + member.displayName
                    }
                }
                if(member.id.toInt() == event?.author?.userID){
                    if(member.communityRoles?.contains("Équipe Entourage") == true || member.communityRoles?.contains("Animateur Entourage") == true){
                        binding.tvAssociation.text = getString(R.string.event_organisez_entourage)
                        binding.tvAssociation.visibility = View.VISIBLE
                    }
                }
            }
            nameOrganizers = nameOrganizers.removePrefix(", ")
            if(numberOrganizer > 2 ){
                nameOrganizers += " + " + (numberOrganizer - 2).toString()
            }
            binding.organizer.content.text = String.format(getString(R.string.event_organisez_by), nameOrganizers)

        }

        eventPresenter.getEvent(eventId.toString())
    }

    fun goDiscussion(){
        VibrationUtil.vibrate(requireContext())
        DetailConversationActivity.isSmallTalkMode = false
        startActivity(
            Intent(context, DetailConversationActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                .putExtras(
                    Bundle().apply {
                        event?.id?.let { putInt(Const.ID, it) }
                        putBoolean(Const.SHOULD_OPEN_KEYBOARD, false)
                        putBoolean(Const.IS_CONVERSATION_1TO1, false)
                        putBoolean(Const.IS_MEMBER, true)
                        putBoolean(Const.IS_CONVERSATION, true)
                    }
                )
        )
    }

    fun requestInAppReview(context: Context) {
        val manager = ReviewManagerFactory.create(context)
        val request = manager.requestReviewFlow()
        request.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val flow = manager.launchReviewFlow(context as Activity, task.result)
                flow.addOnCompleteListener {
                }
            }
        }
    }

    private fun handleParticipateButton() {
        binding.buttonJoin.setOnClickListener {
            if (event?.member == true) {
                if (iAmOrganiser) {
                    CustomAlertDialog.showWithCancelFirst(
                        requireContext(),
                        getString(R.string.delete_event_title),
                        getString(R.string.delete_event_confirmation),
                        getString(R.string.cancel_event),
                        getString(R.string.back)
                    ) {
                        eventPresenter.cancelEvent(eventId)
                    }
                } else {
                    // Même feuille de confirmation que le bandeau « Vous êtes inscrit·e » (EN-9897)
                    isUnregisterSheetVisible.value = true
                }
                return@setOnClickListener
            }

            requestInAppReview(requireContext())
            val meUser = EntourageApplication.me(activity)
            if(meUser?.roles?.contains("Animateur Entourage") == true){
                CustomAlertDialog.showAmbassadorWithTwoButton(requireContext(),
                    onNo = {
                        if (event?.member==false){
                            eventPresenter.joinAsOrganizer(eventId)
                        }
                    }, onYes = {
                        if (event?.member==false){
                            attemptParticipate()
                        }
                    })
            }else{
                if (event?.member==false){
                    attemptParticipate()
                }
            }
        }

    }

    /** Complet : places limitées connues, participants connus et places atteintes. Ne concerne pas les déjà inscrits. */
    private fun isFullForNewcomers(): Boolean {
        val limit = event?.metadata?.placeLimit ?: return false
        val participants = event?.membersCount ?: return false
        return event?.member != true && limit > 0 && participants >= limit
    }

    private fun attemptParticipate() {
        if (isFullForNewcomers()) return
        val placeLimit = event?.metadata?.placeLimit
        if (placeLimit != null && placeLimit != 0) {
            showLimitPlacePopUp()
        } else {
            eventPresenter.participate(eventId)
        }
    }

    private fun handleMembersButton() {
        binding.members.setOnClickListener {
            Timber.wtf("signable : $signable")
            val intent = Intent(context, MembersActivity::class.java).apply {
                // Passage des arguments nécessaires
                putExtra("ID", eventId) // Assure-toi que 'groupId' est un Int
                putExtra("TYPE", MembersType.EVENT.code) // Utilise 'code' pour passer l'enum comme un Int
                putExtra("ROLE", (signable && HomeState.signablePermission))
            }
            startActivity(intent)
            requireActivity().overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
        }
    }

    private fun handleParticipateResponse(isParticipating: Boolean) {
        if (isParticipating) {
            event?.let {event ->
                event.member = !event.member
                //handleCreatePostButton()
                eventPresenter.getEvent(eventId.toString())
                // Écran de confirmation (S02-Inscription) à la place de la conversation : celle-ci s'ouvre
                // seulement si le message de bienvenue a été publié (RESULT_OK).
                joinedLauncher.launch(
                    EventJoinedActivity.intent(
                        requireContext(),
                        eventId,
                        event.title,
                        event.metadata?.startsAt,
                        event.metadata?.endsAt,
                        event.metadata?.displayAddress,
                        event.metadata?.landscapeUrl,
                    )
                )
                shouldShowPopUp = false
            }
        }

    }

    private fun handleLeaveResponse(hasLeft: Boolean) {
        if (isUnregisteringFromBanner) {
            isUnregisteringFromBanner = false
            handleUnregisterFromBannerResponse(hasLeft)
        } else if (hasLeft) {
            requireActivity().finish()
        }
    }

    private fun handleUnregisterFromBannerResponse(hasLeft: Boolean) {
        if (!isAdded || _binding == null) return
        if (!hasLeft) {
            Toast.makeText(requireContext(), R.string.event_unregister_error_toast, Toast.LENGTH_LONG).show()
            return
        }
        event?.member = false
        // Le toast sombre remplace le bandeau vert (maquette « Après désinscription »).
        registrationStatus.value = RegistrationStatusState.CANCELLED
        setupEventJoinButton()
        updateDiscussionVisibility()
        eventPresenter.getEvent(eventId.toString())
    }

    private fun showLimitPlacePopUp() {
        CustomAlertDialog.showLimitedPlacesEvent(
            requireContext(),
            badge = getString(R.string.event_limited_places_badge),
            title = getString(R.string.event_limited_places_modal_title),
            intro = getString(R.string.event_limited_places_modal_intro),
            step1 = getString(R.string.event_limited_places_step1),
            step2 = getString(R.string.event_limited_places_step2),
            step3 = getString(R.string.event_limited_places_step3),
            nudge = getString(R.string.event_limited_places_nudge),
            actionPrimary = getString(R.string.event_limited_places_cta_primary),
            actionSecondary = getString(R.string.event_limited_places_cta_secondary),
            onConfirm = {
                eventPresenter.participate(eventId)
            }
        )
    }

    private fun handleMetaData(tags: Tags?) {
        interestsList.clear()
        event?.interests?.let { groupInterests ->
            tags?.interests?.forEach { interest ->
                if (groupInterests.contains(interest.id)) interest.name?.let {
                    interestsList.add(it)
                }
            }
        }
        binding.interests.adapter?.notifyDataSetChanged()
    }

    private fun initializeMembersPhotos() {
        binding.recyclerView.apply {
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = event?.members?.let { GroupMembersPhotosAdapter(it) }
        }
    }

    private fun initializeInterests() {
        // Accessibilité et public, au même niveau que les catégories (comme dans l'aperçu de création).
        val extraLabels = buildList {
            if (event?.metadata?.pmr == true && event?.online != true) add(getString(R.string.create_event_preview_chip_wheelchair))
            if (event?.metadata?.kidsFriendly == true) add(getString(R.string.create_event_preview_chip_family))
        }
        if (interestsList.isEmpty() && extraLabels.isEmpty()) binding.interests.visibility = View.GONE
        else {
            binding.interests.visibility = View.VISIBLE
            binding.interests.apply {
                val layoutManagerFlex = FlexboxLayoutManager(context)
                layoutManagerFlex.flexDirection = FlexDirection.ROW
                layoutManagerFlex.justifyContent = JustifyContent.FLEX_START
                layoutManager = layoutManagerFlex
                adapter = InterestsAdapter(interestsList, extraLabels)
            }
        }
    }

    private fun onFragmentResult() {
        setFragmentResultListener(Const.REQUEST_KEY_SHOULD_REFRESH) { _, bundle ->
            if (bundle.getBoolean(Const.SHOULD_REFRESH)) eventPresenter.getEvent(eventId.toString())
        }
        // « Quitter l'événement » du menu « … » : même feuille de confirmation que le bandeau (EN-9897)
        setFragmentResultListener(Const.REQUEST_KEY_UNREGISTER_EVENT) { _, _ ->
            isUnregisterSheetVisible.value = true
        }
    }

    override fun onSuppressPost(id: Int) {

    }

    override fun onTranslatePost(id: Int) {

    }

    override fun onReactionClicked(postId: Post, reactionId: Int) {
        if(this.event?.member == false){
            AlertDialog.Builder(context) // Utilise 'this' si c'est dans une activité, ou 'getActivity()' si c'est dans un fragment
                .setTitle("Attention")
                .setMessage("Vous devez rejoindre le groupe pour effectuer cette action.")
                .setPositiveButton("Retour") { dialog, which ->
                    // Code à exécuter lorsque le bouton "Retour" est cliqué.
                    // Si tu ne veux rien faire, tu peux laisser ce bloc vide.
                }
                .show()
            return
        }
        eventPresenter.reactToPost(eventId,postId.id!!, reactionId)
    }

    override fun seeMemberReaction(post: Post) {
        MembersActivity.isFromReact = true
        MembersActivity.postId = post.id!!
        val intent = Intent(context, MembersActivity::class.java).apply {
            // Passage des arguments nécessaires
            putExtra("ID", eventId) // Assure-toi que 'groupId' est un Int
            putExtra("TYPE", MembersType.EVENT.code) // Utilise 'code' pour passer l'enum comme un Int
        }
        startActivity(intent)
        requireActivity().overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    override fun deleteReaction(post: Post) {
        if(this.event?.member == false){
            AlertDialog.Builder(context) // Utilise 'this' si c'est dans une activité, ou 'getActivity()' si c'est dans un fragment
                .setTitle(getString(R.string.attention_pop_title))
                .setMessage(getString(R.string.needs_to_join_group))
                .setPositiveButton(getString(R.string.back)) { dialog, which ->
                    // Code à exécuter lorsque le bouton "Retour" est cliqué.
                    // Si tu ne veux rien faire, tu peux laisser ce bloc vide.
                }
                .show()
            return
        }
        eventPresenter.deleteReactToPost(eventId,post.id!!)
    }

    override fun onSurveyOptionClicked(postId: Int, surveyResponse: MutableList<Boolean>) {
        surveyPresenter.postSurveyResponseEvent(eventId, postId, surveyResponse)
    }

    override fun onDeleteSurveyClick(postId: Int, surveyResponse: MutableList<Boolean>) {
        surveyPresenter.deleteSurveyResponseForEvent(eventId, postId)
    }

    override fun showParticipantWhoVote(survey: Survey, postId: Int, question:String) {
        val intent = Intent(context, ResponseSurveyActivity::class.java).apply {
            ResponseSurveyActivity.survey = survey
            ResponseSurveyActivity.isGroup = false
            ResponseSurveyActivity.itemId = eventId
            ResponseSurveyActivity.postId = postId
            ResponseSurveyActivity.question = question

        }
        startActivity(intent)
        requireActivity().overrideTransitionCompat(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    companion object {
        var shouldAddToAgenda = false
    }

    override fun onMapReady(googleMap: GoogleMap) {
        mMap = googleMap
        val latitude = event?.location?.latitude ?: 0.0
        val longitude = event?.location?.longitude ?: 0.0
        val latLong = LatLng(latitude, longitude)
        googleMap.addMarker(
            MarkerOptions().position(latLong)
        )
        val cameraPosition = CameraPosition.Builder()
            .target(LatLng(latitude, longitude)).zoom(ZOOM).build()
        googleMap.animateCamera(
            CameraUpdateFactory
                .newCameraPosition(cameraPosition)
        )
        googleMap.setOnMapClickListener {
            openMap()
        }
    }

    override fun onStop() {
        super.onStop()
        binding.mapView.onStop()
    }

    override fun onDestroy() {
        binding.mapView.onDestroy()
        super.onDestroy()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        binding.mapView.onLowMemory()
    }
}