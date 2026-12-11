package com.openwear.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.openwear.ble.BleManager
import com.openwear.navigation.AppMapStyle
import com.openwear.navigation.NavigationManager
import com.openwear.navigation.NavigationState
import com.openwear.navigation.PlaceSearchResult
import com.openwear.navigation.TravelMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NavigateViewModel @Inject constructor(
    private val navigationManager: NavigationManager,
    private val bleManager: BleManager
) : ViewModel() {

    val navState: StateFlow<NavigationState> = navigationManager.state
    val uploadProgress: StateFlow<Float?> = bleManager.dialUploadProgress
    val uploadStatus: StateFlow<String?> = bleManager.dialUploadStatus
    val uploadFailed: StateFlow<Boolean> = bleManager.dialUploadFailed

    private val _searchResults = MutableStateFlow<List<PlaceSearchResult>>(emptyList())
    val searchResults: StateFlow<List<PlaceSearchResult>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    fun refreshLocation() {
        navigationManager.refreshCurrentLocation()
        navigationManager.refreshMiniMapPreview()
    }

    fun search(query: String) {
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isSearching.value = true
            _searchResults.value = navigationManager.searchPlaces(query)
            _isSearching.value = false
        }
    }

    fun clearSearch() {
        _searchResults.value = emptyList()
    }

    fun startNavigation(place: PlaceSearchResult) {
        _searchResults.value = emptyList()
        navigationManager.startNavigation(place)
    }

    fun stopNavigation() {
        navigationManager.stopNavigation()
    }

    fun setTravelMode(mode: TravelMode) {
        navigationManager.setTravelMode(mode)
    }

    fun setMapStyle(style: AppMapStyle) {
        navigationManager.setMapStyle(style)
    }

    fun setFollowMe(enabled: Boolean) {
        navigationManager.setFollowMe(enabled)
    }

    fun navigateToPin(lat: Double, lon: Double) {
        navigationManager.navigateToPin(lat, lon)
    }

    fun saveCurrentDestinationAs(tag: String) {
        navigationManager.saveCurrentDestinationAs(tag)
    }

    fun setTurnAlertsEnabled(enabled: Boolean) {
        navigationManager.setTurnAlertsEnabled(enabled)
    }

    fun setAutoMiniMapEnabled(enabled: Boolean) {
        navigationManager.setAutoMiniMapEnabled(enabled)
    }

    fun setFastVectorMapEnabled(enabled: Boolean) {
        navigationManager.setFastVectorMapEnabled(enabled)
    }

    fun setAutoWakeNearTurn(enabled: Boolean) {
        navigationManager.setAutoWakeNearTurn(enabled)
    }

    fun setGmapsBridgeEnabled(enabled: Boolean) {
        navigationManager.setGmapsBridgeEnabled(enabled)
    }

    fun setRestoreFaceAfterNav(enabled: Boolean) {
        navigationManager.setRestoreFaceAfterNav(enabled)
    }

    fun restoreLastWatchFaceNow() {
        navigationManager.restoreLastWatchFaceNow()
    }

    fun projectMiniMapToWatch() {
        navigationManager.projectMiniMapToWatch()
    }

    fun cancelUpload() {
        bleManager.cancelWatchFaceUpload()
    }
}
