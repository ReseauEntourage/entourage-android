package social.entourage.android.guide

import android.Manifest
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.MutableLiveData
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.snackbar.Snackbar
import social.entourage.android.BuildConfig
import social.entourage.android.Constants
import social.entourage.android.EntourageApplication
import social.entourage.android.R
import social.entourage.android.RefreshController
import social.entourage.android.api.model.LocationPoint
import social.entourage.android.api.model.guide.ClusterPoi
import social.entourage.android.api.model.guide.Poi
import social.entourage.android.base.location.LocationUtils
import social.entourage.android.databinding.FragmentGuideMapBinding
import social.entourage.android.guide.filter.GuideFilter.Companion.instance
import social.entourage.android.guide.filter.GuideFilterFragment
import social.entourage.android.guide.poi.PoiListFragment
import social.entourage.android.guide.poi.PoiRenderer
import social.entourage.android.guide.poi.PoisAdapter
import social.entourage.android.guide.poi.ReadPoiFragment
import social.entourage.android.guide.poi.ReadPoiFragment.Companion.newInstance
import social.entourage.android.home.pedago.PedagoDetailActivity
import social.entourage.android.tools.EntLinkMovementMethod
import social.entourage.android.tools.log.AnalyticsEvents
import social.entourage.android.tools.utils.Utils
import social.entourage.android.tools.view.EntSnackbar
import social.entourage.android.user.partner.PartnerFragment
import timber.log.Timber

class GuideMapFragment :
    Fragment(),
    PoiListFragment,
    GoogleMap.OnMarkerClickListener,
    OnMapReadyCallback {
    private var eventLongClick: String = AnalyticsEvents.EVENT_GUIDE_LONGPRESS
    private var isFullMapShown = true
    var map: GoogleMap? = null

    var isMapReady = MutableLiveData<Boolean>()
    private var originalMapLayoutHeight = 0

    private val requestPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            if(permissions.entries.any {
                    it.value
                }) {
                RefreshController.shouldRefreshLocationPermission = true
                onLocationPermissionGranted(true)
            }
        }

    private fun centerMap(latLng: LatLng, animate: Boolean = true) {
        val cameraPosition = CameraPosition(latLng, presenter.previousCameraZoom, 0F, 0F)
        centerMap(cameraPosition, animate)
    }

    private fun centerMap(cameraPosition: CameraPosition, animate: Boolean = true) {
        val update = CameraUpdateFactory.newCameraPosition(cameraPosition)
        if (animate) map?.animateCamera(update, 300, null) else map?.moveCamera(update)
        saveCameraPosition()
    }

    private fun saveCameraPosition() {
        map?.cameraPosition?.let {
            presenter.lastCameraPosition = it
        }
    }

    // Centrage immédiat (sans animation) : la première requête des POI part juste après, elle doit
    // viser la bonne position et pas la caméra par défaut en 0,0 (que le serveur refuse en 500).
    private fun initializeMapZoom() {
        EntourageApplication.get().authenticationController.me?.address?.let {
            centerMap(LatLng(it.latitude, it.longitude), animate = false)
        } ?: run {
            centerMap(presenter.lastCameraPosition, animate = false)
        }
    }

    // ----------------------------------
    // LIFECYCLE
    // ----------------------------------

    private fun showAllowGeolocationDialog(source: Int) {
        activity?.let {
            @StringRes var messagedId = R.string.map_error_geolocation_disabled_use_entourage
            val eventName = when (source) {
                GEOLOCATION_POPUP_GUIDE_RECENTER -> {
                    messagedId = R.string.map_error_geolocation_disabled_recenter
                    AnalyticsEvents.EVENT_GUIDE_ACTIVATE_GEOLOC_RECENTER
                }
                else -> AnalyticsEvents.EVENT_FEED_ACTIVATE_GEOLOC_FROM_BANNER
            }

            AlertDialog.Builder(it)
                .setMessage(messagedId)
                .setPositiveButton(R.string.activate) { _: DialogInterface?, _: Int ->
                    AnalyticsEvents.logEvent(eventName)
                    try {
                        if (!LocationUtils.isLocationPermissionGranted()
                            || shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION)
                        ) {
                            requestPermissionLauncher.launch(arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            ))
                        } else {
                            // User selected "Never ask again", so show the settings page
                            startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        }
                    } catch (e: IllegalStateException) {
                        Timber.w(e)
                    }
                }
                .setNegativeButton(R.string.map_permission_refuse, null)
                .show()
        }
    }

    private fun onLocationPermissionGranted(isPermissionGranted: Boolean) =
        updateGeolocBanner()

    @SuppressLint("MissingPermission")
    private fun updateGeolocBanner() {
        val granted = LocationUtils.isLocationPermissionGranted()
        try {
            poisAdapter.setGeolocStatusIcon(granted)
            map?.isMyLocationEnabled = granted
            if (granted) {
                fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                    poisAdapter.lastLocation = location?.let { LocationPoint(it.latitude, it.longitude) }
                }
            } else {
                poisAdapter.lastLocation = null
            }
        } catch (ex: SecurityException) {
            Timber.w(ex)
        } catch (ex: Exception) {
            Timber.e(ex)
        }
    }

    @SuppressLint("MissingPermission")
    private fun onFollowGeolocation() {
        AnalyticsEvents.logEvent(AnalyticsEvents.EVENT_FEED_RECENTERCLICK)
        // Check if geolocation is enabled
        if (!LocationUtils.isLocationPermissionGranted()) {
            showAllowGeolocationDialog(GEOLOCATION_POPUP_GUIDE_RECENTER)
        } else {
            try {
                fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                    location?.let {
                        centerMap(LatLng(it.latitude, it.longitude))
                        poisAdapter.lastLocation = LocationPoint(it.latitude, it.longitude)
                    }
                }
            } catch (ex: SecurityException) {
                Timber.w(ex)
            }
        }
    }

    // ----------------------------------
    // ATTRIBUTES
    // ----------------------------------

    private lateinit var binding: FragmentGuideMapBinding
    private var isAlertTextVisible: Boolean = false

    private var presenter: GuideMapPresenter = GuideMapPresenter(this)

    private var onMapReadyCallback: OnMapReadyCallback? = null
    private val poisAdapter: PoisAdapter = PoisAdapter()
    private var mapRenderer: PoiRenderer = PoiRenderer()
    private var toReturn: View? = null
    private val fusedLocationClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(requireContext())
    }

    // ----------------------------------
    // LIFECYCLE
    // ----------------------------------

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        if (toReturn == null) {
            binding= FragmentGuideMapBinding.inflate(inflater, container, false)
            toReturn = binding.root
        }
        return toReturn
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        initializeMap()
        initializeAlertBanner()
        initializePopups()
        initializePOIList()
        initializeFloatingButtons()
        initializeFilterButton()
        initializeAirConditionedButton()
    }

    override fun onStart() {
        super.onStart()
        presenter.start()
        showInfoPopup()
    }

    fun onBackPressed(): Boolean {
        return false
    }

    private fun onShowFilter() {
        AnalyticsEvents.logEvent(AnalyticsEvents.ACTION_GUIDE_SHOWFILTERS)
        try {
            GuideFilterFragment().show(parentFragmentManager, GuideFilterFragment.TAG)
        } catch (e: IllegalStateException) {
            Timber.w(e)
        }
    }

    // Méthode pour vider la carte
    fun clearMap() {
        map?.clear()
    }

    // Méthode pour afficher les clusters et POIs
    fun putClustersAndPoisOnMap(clustersAndPois: List<ClusterPoi>) {
        val poisToAdd = mutableListOf<Poi>() // Liste pour stocker les POIs à ajouter à l'adaptateur

        clustersAndPois.forEach { item ->
            val position = LatLng(item.latitude, item.longitude)
            when (item.type) {
                "cluster" -> {
                    // Créer un marqueur personnalisé pour le cluster
                    val markerOptions = MarkerOptions()
                        .position(position)
                        .icon(createClusterIcon(item.count))
                        .title("Cluster de ${item.count} POIs")

                    map?.addMarker(markerOptions)
                }
                "poi" -> {
                    // Utiliser le PoiRenderer pour les POIs
                    val poi = item.toPoi()
                    context?.let { safeContext ->  // Vérification du contexte
                        mapRenderer.getMarkerOptions(poi, safeContext)?.let { markerOptions ->
                            map?.addMarker(markerOptions)?.apply {
                                this.tag = poi
                            }
                        }
                    }
                    // Ajouter le POI à la liste des POIs à ajouter à l'adaptateur
                    poisToAdd.add(poi)
                }
            }
        }

        // Ajouter les POIs à l'adaptateur (toujours vider d'abord pour ne pas garder les POIs de l'état précédent)
        poisAdapter.removeAll()
        if (poisToAdd.isNotEmpty()) {
            poisAdapter.addItems(poisToAdd)
        }
        isMapReady = MutableLiveData(true)
    }

    private fun createClusterIcon(poiCount: Int): BitmapDescriptor {
        val iconSize = 100  // Taille de l'icône
        val bitmap = createBitmap(iconSize, iconSize)
        val canvas = Canvas(bitmap)

        context?.let { safeContext ->  // Vérification que le contexte est disponible
            // Récupérer les couleurs à partir des ressources
            val orangeSecondaryLocal = ContextCompat.getColor(safeContext, R.color.orange)
            val orangeTextMapLocal = ContextCompat.getColor(safeContext, R.color.white)

            // Dessiner le fond de l'icône (un cercle par exemple)
            val paint = Paint().apply {
                color = orangeSecondaryLocal  // Utiliser la couleur orange_secondary_local
                isAntiAlias = true
            }
            val radius = iconSize / 2f
            canvas.drawCircle(radius, radius, radius, paint)

            // Dessiner le texte (nombre de POIs)
            paint.color = orangeTextMapLocal  // Utiliser la couleur orange_text_map_local
            paint.textSize = 40f
            paint.textAlign = Paint.Align.CENTER

            val textX = radius
            val textY = radius - (paint.descent() + paint.ascent()) / 2
            canvas.drawText(poiCount.toString(), textX, textY, paint)
        }

        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

    // Convertir ClusterPoi en Poi pour l'utiliser avec PoiRenderer
    private fun ClusterPoi.toPoi(): Poi {
        return Poi().apply {
            id = this@toPoi.id?.toLong() ?: 0
            uuid = this@toPoi.uuid ?: "" // Transférez le uuid ici
            name = this@toPoi.name ?: "Unnamed POI"
            latitude = this@toPoi.latitude
            longitude = this@toPoi.longitude
            categoryId = this@toPoi.category_id ?: 0
        }
    }

    private fun onDisplayToggle() {
        AnalyticsEvents.logEvent(if (!isFullMapShown) AnalyticsEvents.ACTION_GUIDE_SHOWMAP else AnalyticsEvents.ACTION_GUIDE_SHOWLIST)
        togglePOIList()
    }

    fun onSolidarityGuideFilterChanged() {
        initializeFilterButton()
        map?.clear()
        presenter.clear()
        poisAdapter.removeAll()
        presenter.updatePoisAndClusters(map)
    }

    // ----------------------------------
    // PUBLIC METHODS
    // ----------------------------------
    fun putPoiOnMap(pois: List<Poi>?) {
        if (activity != null) {
            clearOldPois()
            if (!pois.isNullOrEmpty()) {
                val poiCollection = presenter.removeRedundantPois(pois)
                map?.let { map ->
                    poiCollection.forEach { poi ->
                        mapRenderer.getMarkerOptions(poi, requireContext())?.let { markerOptions ->
                            map.addMarker(markerOptions).apply {
                                this?.tag = poi
                            }
                        }
                    }
                    hideEmptyListPopup()
                }
                poisAdapter.let {
                    val previousPoiCount = it.dataItemCount
                    it.addItems(poiCollection)
                    if (previousPoiCount == 0) {
                        binding.fragmentGuidePoisView.scrollToPosition(0)
                    }
                }
            } else {
                if (!isInfoPopupVisible) {
                    showEmptyListPopup()
                }
                if (poisAdapter.dataItemCount == 0) {
                    hidePOIList()
                }
            }
        }
    }

    fun showErrorMessage() {
        activity?.window?.decorView?.rootView?.let {
            EntSnackbar.make(it, R.string.network_error, Snackbar.LENGTH_LONG).show()
        }
    }

    // ----------------------------------
    // PRIVATE METHODS
    // ----------------------------------
    private fun initializeMap() {
        presenter.previousCameraLocation = presenter.cameraPositionToLocation(null, presenter.lastCameraPosition)
        originalMapLayoutHeight = resources.getDimension(R.dimen.solidarity_guide_map_height).toInt()
        if (onMapReadyCallback == null) {
            onMapReadyCallback = OnMapReadyCallback { googleMap: GoogleMap -> this.onMapReady(googleMap) }
        }
    }

    private fun clearOldPois() {
        //TODO UNCOMMENT FOR PROD
        //presenter.clear()-
        poisAdapter.removeAll()
        map?.clear()
    }

    @SuppressLint("MissingPermission")
    override fun onMapReady(googleMap: GoogleMap) {

        map = googleMap
        //we forced the setting of the map anyway
        if (activity == null) {
            Timber.e("No activity found")
            return
        }

        val isLocationPermissionGranted = LocationUtils.isLocationPermissionGranted()
        onLocationPermissionGranted(isLocationPermissionGranted)

        googleMap.isMyLocationEnabled = isLocationPermissionGranted

        googleMap.uiSettings.isMyLocationButtonEnabled = false
        googleMap.uiSettings.isMapToolbarEnabled = false
        googleMap.setMapStyle(
            MapStyleOptions.loadRawResourceStyle(
                requireContext(),
                R.raw.map_styles_json
            )
        )

        initializeMapZoom()
        map?.setOnMarkerClickListener(this)

        // Appel pour charger les clusters et POIs au démarrage
        presenter.updatePoisAndClusters(map)

        // Gestion du zoom/dézoom ou des mouvements de caméra
        map?.setOnCameraIdleListener {
            map?.cameraPosition?.let { position ->
                val newLocation = presenter.cameraPositionToLocation(null, position)
                val newZoom = position.zoom
                if (newZoom / presenter.previousCameraZoom >= ZOOM_REDRAW_LIMIT || newLocation.distanceTo(presenter.previousCameraLocation ?: newLocation) >= REDRAW_LIMIT) {
                    presenter.previousCameraZoom = newZoom
                    presenter.previousCameraLocation = newLocation
                    presenter.updatePoisAndClusters(map)
                }
            }
        }
        isMapReady.value = true
    }

    override fun showPoiDetails(poi: Poi, isTxtSearch:Boolean) {
        AnalyticsEvents.logEvent(AnalyticsEvents.ACTION_GUIDE_POI)
        try {
            poi.partner_id?.let { partner_id ->
                PartnerFragment.newInstance(partner_id).show(parentFragmentManager, PartnerFragment.TAG)
            } ?: run {

                val stringFilters = when {
                    isTxtSearch -> "TXT"
                    instance.hasFilteredCategories() -> instance.getFiltersSelected()
                    else -> "ALL"
                }

                newInstance(poi,stringFilters).show(parentFragmentManager, ReadPoiFragment.TAG)
            }
        } catch (e: IllegalStateException) {
            Timber.w(e)
        }
    }

    private fun initializeAlertBanner() {
        isAlertTextVisible = false
        binding.fragmentGuideAlertDescription.setHtmlString(getString(R.string.guide_alert_info_text), EntLinkMovementMethod)
        binding.fragmentGuideAlertArrow.setOnClickListener {onClickAlertArrow()}
        binding.fragmentGuideAlert.setOnClickListener {onClickAlertArrow()}
    }

    private fun onClickAlertArrow() {
        if(!isAlertTextVisible) {
            isAlertTextVisible = true
            binding.fragmentGuideAlertDescription.visibility = View.VISIBLE
            binding.fragmentGuideAlertArrow.setImageDrawable((AppCompatResources.getDrawable(requireContext(), R.drawable.ic_expand_less_black_24dp)))
        } else {
            isAlertTextVisible = false
            binding.fragmentGuideAlertDescription.visibility = View.GONE
            binding.fragmentGuideAlertArrow.setImageDrawable((AppCompatResources.getDrawable(requireContext(), R.drawable.ic_expand_more_black_24dp)))
        }
    }

    // ----------------------------------
    // EMPTY LIST POPUP
    // ----------------------------------
    private fun initializePopups() {
        binding.fragmentGuideEmptyListPopup.setOnClickListener {onEmptyListPopupClose()}
        binding.fragmentGuideInfoPopupClose.setOnClickListener {onInfoPopupClose()}
        binding.fragmentGuideInfoPopup.setOnClickListener {onInfoPopupClose()}
        val proposePOIUrl = (activity as? GDSMainActivity)?.getLink(Constants.PROPOSE_POI_ID) ?: ""
        hideInfoPopup()
        binding.fragmentGuideEmptyListPopupText.movementMethod = EntLinkMovementMethod
        binding.fragmentGuideEmptyListPopupText.text = Utils.fromHtml(getString(R.string.map_poi_empty_popup, proposePOIUrl))
    }

    private fun onEmptyListPopupClose() {
        //TODO add an "never display" button
        presenter.isShowNoPOIsPopup = false
        hideEmptyListPopup()
    }

    private fun showEmptyListPopup() {
        if (presenter.isShowNoPOIsPopup) {
            binding.fragmentGuideEmptyListPopup.visibility = View.VISIBLE
        }
    }

    private fun hideEmptyListPopup() {
        binding.fragmentGuideEmptyListPopup.visibility = View.GONE
    }

    // ----------------------------------
    // INFO POPUP
    // ----------------------------------
    private fun onInfoPopupClose() {
        presenter.isShowInfoPOIsPopup = false
        hideInfoPopup()
    }

    private fun showInfoPopup() {
        if (!presenter.isShowInfoPOIsPopup) {
            binding.fragmentGuideInfoPopup.visibility = View.VISIBLE
        }
    }

    private fun hideInfoPopup() {
        binding.fragmentGuideInfoPopup.visibility = View.GONE
    }

    private val isInfoPopupVisible: Boolean
        get() = binding.fragmentGuideInfoPopup.isVisible

    // ----------------------------------
    // POI List
    // ----------------------------------
    private fun initializePOIList() {
        binding.fragmentGuidePoisView.layoutManager = LinearLayoutManager(context)
        onMapReadyCallback?.let { poisAdapter.setOnMapReadyCallback(it) }
        poisAdapter.setOnFollowButtonClickListener { onFollowGeolocation() }
        binding.fragmentGuidePoisView.adapter = poisAdapter
    }

    private fun togglePOIList() {
        if (isFullMapShown) {
            showPOIList()
        } else {
            hidePOIList()
        }
    }

    private fun hidePOIList() {
        if (isFullMapShown) {
            return
        }
        binding.uiViewEmptyList.visibility = View.GONE
        isFullMapShown = true
        binding.fragmentGuideDisplayToggle.setImageDrawable(AppCompatResources.getDrawable(requireContext(), R.drawable.ic_list_white_24dp))
        ensureMapVisible()
        val targetHeight = binding.fragmentGuideMainLayout.measuredHeight
        val anim = ValueAnimator.ofInt(originalMapLayoutHeight, targetHeight)
        anim.addUpdateListener { valueAnimator: ValueAnimator -> onAnimationUpdate(valueAnimator) }
        anim.start()
    }

    private fun showPOIList() {
        if (!isFullMapShown) {
            return
        }
        isFullMapShown = false
        binding.fragmentGuideDisplayToggle.setImageDrawable(AppCompatResources.getDrawable(requireContext(), R.drawable.ic_map_white_24dp))
        hideInfoPopup()
        hideEmptyListPopup()
        val anim = ValueAnimator.ofInt(binding.fragmentGuideMainLayout.measuredHeight, originalMapLayoutHeight)
        anim.addUpdateListener { valueAnimator: ValueAnimator -> onAnimationUpdate(valueAnimator) }
        anim.start()

        binding.uiViewEmptyList.visibility = if (poisAdapter.dataItemCount == 0)  View.VISIBLE else View.GONE
    }

    private fun ensureMapVisible() {
        binding.fragmentGuidePoisView.scrollToPosition(0)
    }

    // ----------------------------------
    // Floating Buttons
    // ----------------------------------
    private fun initializeFloatingButtons() {
        // Guide starts in full map mode, adjust the text accordingly
        if (context == null) return
        binding.fragmentGuideDisplayToggle.setImageDrawable(AppCompatResources.getDrawable(requireContext(), R.drawable.ic_list_white_24dp))
        binding.fragmentGuideDisplayToggle.setOnClickListener {onDisplayToggle()}
        binding.buttonGuideHelp.setOnClickListener {
            onGuideHelpClicked()
        }
    }

    private fun onGuideHelpClicked() {
        // Launch PedagoDetailActivity
        PedagoDetailActivity.hashId = BuildConfig.PEDAGO_GUIDE_ID
        activity?.startActivity(Intent(activity, PedagoDetailActivity::class.java))
    }

    private fun initializeFilterButton() {
        binding.fragmentGuideFilterButton.let {
            it.setOnClickListener {onShowFilter()}
            it.setText(if (instance.hasFilteredCategories()) R.string.guide_filters_activated else R.string.guide_no_filter)
        }
    }

    private fun initializeAirConditionedButton() {
        binding.fragmentGuideAirConditionedToggle.setOnClickListener { onAirConditionedToggleClicked() }
        updateAirConditionedButton()
    }

    private fun onAirConditionedToggleClicked() {
        instance.isAirConditionedSelected = !instance.isAirConditionedSelected
        updateAirConditionedButton()
        onSolidarityGuideFilterChanged()
    }

    private fun updateAirConditionedButton() {
        if (context == null) return
        val colorRes = if (instance.isAirConditionedSelected) R.color.accent else R.color.grey
        binding.fragmentGuideAirConditionedToggle.backgroundTintList =
            ContextCompat.getColorStateList(requireContext(), colorRes)
    }

    private fun onAnimationUpdate(valueAnimator: ValueAnimator) {
        poisAdapter.setMapHeight(valueAnimator.animatedValue as Int)
        binding.fragmentGuidePoisView.layoutManager?.requestLayout()
    }

    companion object {
        // Constants used to track the source call of the geolocation popup
        private const val GEOLOCATION_POPUP_GUIDE_RECENTER = 3
        const val ZOOM_REDRAW_LIMIT = 1.1f
        const val REDRAW_LIMIT = 300
        // ----------------------------------
        // CONSTANTS
        // ----------------------------------
        const val TAG = "social.entourage.android.fragment_guide"
        const val MAX_ZOOM_VALUE = 14.0F
    }

    override fun onMarkerClick(marker: Marker): Boolean {
        val poi = marker.tag as? Poi
        val cluster = marker.title?.startsWith("Cluster") == true

        if (cluster) {
            val currentZoom = map?.cameraPosition?.zoom ?: 10f
            map?.animateCamera(
                CameraUpdateFactory.newLatLngZoom(marker.position, currentZoom + 2f) // Zoom in on the cluster
            )
            return true
        }

        poi?.let {
            showPoiDetails(it, false)
        }

        return true
    }

}
