package com.openwear.ui.navigate

import android.Manifest
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.openwear.navigation.AppMapStyle
import com.openwear.navigation.TravelMode
import com.openwear.ui.components.StatCard
import com.openwear.ui.theme.*
import com.openwear.viewmodel.NavigateViewModel
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.roundToInt

private fun tileSourceFor(style: AppMapStyle): ITileSource = when (style) {
    AppMapStyle.VOYAGER -> XYTileSource(
        "CartoVoyager", 0, 19, 256, ".png",
        arrayOf("https://basemaps.cartocdn.com/rastertiles/voyager/")
    )
    AppMapStyle.DARK -> XYTileSource(
        "CartoDark", 0, 19, 256, ".png",
        arrayOf("https://basemaps.cartocdn.com/rastertiles/dark_all/")
    )
    AppMapStyle.TERRAIN -> XYTileSource(
        "OpenTopoMap", 0, 17, 256, ".png",
        arrayOf("https://a.tile.opentopomap.org/")
    )
    AppMapStyle.SATELLITE -> object : OnlineTileSourceBase(
        "EsriWorldImagery", 0, 18, 256, "",
        arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/")
    ) {
        override fun getTileURLString(pMapTileIndex: Long): String {
            return "$baseUrl${MapTileIndex.getZoom(pMapTileIndex)}/${MapTileIndex.getY(pMapTileIndex)}/${MapTileIndex.getX(pMapTileIndex)}"
        }
    }
    AppMapStyle.STANDARD -> TileSourceFactory.MAPNIK
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun NavigateScreen(
    viewModel: NavigateViewModel = hiltViewModel()
) {
    val navState by viewModel.navState.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val uploadProgress by viewModel.uploadProgress.collectAsState()
    val uploadStatus by viewModel.uploadStatus.collectAsState()
    val uploadFailed by viewModel.uploadFailed.collectAsState()

    val locationPerm = rememberPermissionState(Manifest.permission.ACCESS_FINE_LOCATION)
    var query by remember { mutableStateOf("") }
    var mapExpanded by remember { mutableStateOf(false) }
    var showLayerMenu by remember { mutableStateOf(false) }
    var showAllSteps by remember { mutableStateOf(false) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    LaunchedEffect(locationPerm.status.isGranted) {
        Configuration.getInstance().userAgentValue = "DWear-Android/1.0"
        if (locationPerm.status.isGranted) {
            viewModel.refreshLocation()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 104.dp, top = 8.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Navigate",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (!locationPerm.status.isGranted) {
                    TextButton(onClick = { locationPerm.launchPermissionRequest() }) {
                        Text("Grant GPS")
                    }
                } else {
                    IconButton(onClick = {
                        viewModel.setFollowMe(true)
                        viewModel.refreshLocation()
                    }) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Center GPS", tint = TealPrimary)
                    }
                }
            }
        }

        // Search + Travel Mode + Quick POI Chips + Recent Places
        item {
            StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search place or hold map to drop pin...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.search(query) }),
                    trailingIcon = {
                        Row {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = {
                                    query = ""
                                    viewModel.clearSearch()
                                }) {
                                    Icon(Icons.Default.Clear, "Clear")
                                }
                            }
                            IconButton(onClick = { viewModel.search(query) }) {
                                if (isSearching) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Search, "Search")
                                }
                            }
                        }
                    }
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TravelMode.entries.forEach { mode ->
                        FilterChip(
                            selected = navState.travelMode == mode,
                            onClick = { viewModel.setTravelMode(mode) },
                            label = { Text(mode.label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Quick Saved Places (Home / Work / Gym)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Home", "Work", "Gym").forEach { tag ->
                        val saved = navState.savedPlaces[tag]
                        FilterChip(
                            selected = saved != null,
                            onClick = {
                                if (saved != null && navState.destination == null) {
                                    query = saved.displayName
                                    viewModel.startNavigation(saved)
                                } else if (navState.destination != null) {
                                    viewModel.saveCurrentDestinationAs(tag)
                                }
                            },
                            label = {
                                Text(
                                    if (saved != null) "$tag ★" else "+ $tag",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Quick Nearby POIs
                Spacer(Modifier.height(6.dp))
                val pois = listOf("Fuel" to "fuel", "Food" to "restaurant", "Hospital" to "hospital", "Parking" to "parking", "Cafe" to "cafe")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(pois.size) { idx ->
                        val (label, q) = pois[idx]
                        AssistChip(
                            onClick = {
                                query = label
                                viewModel.search(q)
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Recent Destinations
                if (navState.recentPlaces.isNotEmpty() && searchResults.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(navState.recentPlaces.size) { idx ->
                            val place = navState.recentPlaces[idx]
                            SuggestionChip(
                                onClick = {
                                    query = place.displayName.substringBefore(",")
                                    viewModel.startNavigation(place)
                                },
                                label = {
                                    Text(
                                        place.displayName.substringBefore(","),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                }

                if (searchResults.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    searchResults.forEach { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    query = place.displayName.substringBefore(",")
                                    viewModel.startNavigation(place)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Place, null, tint = TealPrimary, modifier = Modifier.size(18.dp))
                            Text(
                                place.displayName,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Active Turn-by-Turn Card + Expandable Step List
        if (navState.isNavigating) {
            val step = navState.steps.getOrNull(navState.currentStepIndex)
            val distText = if (navState.distanceToNextTurnM >= 1000) {
                "%.1f km".format(navState.distanceToNextTurnM / 1000.0)
            } else {
                "${navState.distanceToNextTurnM.roundToInt()} m"
            }
            val remKm = "%.1f km".format(navState.remainingDistanceM / 1000.0)
            item {
                StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(TealPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                step?.arrow ?: "⬆",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TealPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "$distText • ${step?.instruction ?: "Navigating"}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${navState.etaMinutes} min • $remKm left • ${navState.currentSpeedKmh.roundToInt()} km/h",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.stopNavigation() }) {
                            Icon(Icons.Default.Close, "Stop Navigation", tint = CoralPrimary)
                        }
                    }
                    if (navState.steps.isNotEmpty()) {
                        TextButton(
                            onClick = { showAllSteps = !showAllSteps },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(if (showAllSteps) "Hide Steps" else "All Steps (${navState.steps.size})")
                        }
                        if (showAllSteps) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                navState.steps.drop(navState.currentStepIndex).take(8).forEach { s ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(s.arrow, color = TealPrimary, fontWeight = FontWeight.Bold)
                                        Text(
                                            s.instruction,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${s.distanceMeters.roundToInt()}m",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive OpenStreetMap View with Layers, Expand, Zoom & Long-Press Pin Drop
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (mapExpanded) 540.dp else 360.dp)
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { ctx ->
                            MapView(ctx).apply {
                                setTileSource(tileSourceFor(navState.mapStyle))
                                setMultiTouchControls(true)
                                controller.setZoom(16.0)
                                mapViewRef = this
                            }
                        },
                        update = { mapView ->
                            val targetSource = tileSourceFor(navState.mapStyle)
                            if (mapView.tileProvider.tileSource.name() != targetSource.name()) {
                                mapView.setTileSource(targetSource)
                            }
                            mapView.overlays.clear()

                            // Long-press anywhere to drop destination pin
                            mapView.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                                override fun singleTapConfirmedHelper(p: GeoPoint?) = false
                                override fun longPressHelper(p: GeoPoint?): Boolean {
                                    p?.let { viewModel.navigateToPin(it.latitude, it.longitude) }
                                    return true
                                }
                            }))

                            val cur = navState.currentLocation
                            if (cur != null) {
                                val pt = GeoPoint(cur.lat, cur.lon)
                                if (navState.followMe) {
                                    mapView.controller.animateTo(pt)
                                    mapView.mapOrientation = if (navState.isNavigating) -navState.currentBearingDeg else 0f
                                }
                                val marker = Marker(mapView).apply {
                                    position = pt
                                    title = "You"
                                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                }
                                mapView.overlays.add(marker)
                            }
                            if (navState.routePoints.size >= 2) {
                                val line = Polyline().apply {
                                    setPoints(navState.routePoints.map { GeoPoint(it.lat, it.lon) })
                                    outlinePaint.color = AndroidColor.parseColor("#00BFA5")
                                    outlinePaint.strokeWidth = 12f
                                }
                                mapView.overlays.add(line)
                            }
                            navState.destination?.let { dst ->
                                val dm = Marker(mapView).apply {
                                    position = GeoPoint(dst.lat, dst.lon)
                                    title = navState.destinationName ?: "Destination"
                                }
                                mapView.overlays.add(dm)
                            }
                            mapView.invalidate()
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top-right Map Style Layer Switcher
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showLayerMenu = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Layers, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(navState.mapStyle.label, style = MaterialTheme.typography.labelSmall)
                        }
                        DropdownMenu(
                            expanded = showLayerMenu,
                            onDismissRequest = { showLayerMenu = false }
                        ) {
                            AppMapStyle.entries.forEach { style ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            style.label,
                                            fontWeight = if (style == navState.mapStyle) FontWeight.Bold else FontWeight.Normal,
                                            color = if (style == navState.mapStyle) TealPrimary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    onClick = {
                                        viewModel.setMapStyle(style)
                                        showLayerMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Bottom-right Zoom, Follow-Me & Expand Controls
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SmallFloatingActionButton(
                            onClick = { mapExpanded = !mapExpanded },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Icon(
                                if (mapExpanded) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                                contentDescription = "Expand Map"
                            )
                        }
                        SmallFloatingActionButton(
                            onClick = { viewModel.setFollowMe(!navState.followMe) },
                            containerColor = if (navState.followMe) TealPrimary else MaterialTheme.colorScheme.surface
                        ) {
                            Icon(
                                Icons.Default.Explore,
                                contentDescription = "Follow Me",
                                tint = if (navState.followMe) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        SmallFloatingActionButton(
                            onClick = { mapViewRef?.controller?.zoomIn() },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Zoom In")
                        }
                        SmallFloatingActionButton(
                            onClick = { mapViewRef?.controller?.zoomOut() },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Icon(Icons.Default.Remove, contentDescription = "Zoom Out")
                        }
                    }
                }
            }
        }

        // Watch Mini-Map Dial & Turn-by-Turn Projection Card
        item {
            StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(CircleShape)
                            .background(Color.Black)
                            .border(2.dp, TealPrimary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        navState.miniMapPreview?.let { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Watch Mini-Map Preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } ?: Icon(
                            Icons.Default.Map,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Watch Map Projection", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        val isUploading = uploadProgress != null && uploadProgress!! < 1f && !uploadFailed
                        Button(
                            onClick = {
                                if (isUploading) viewModel.cancelUpload()
                                else viewModel.projectMiniMapToWatch()
                            },
                            enabled = !navState.isProjectingMap,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = when {
                                    isUploading -> CoralPrimary
                                    uploadFailed -> OrangePrimary
                                    else -> TealPrimary
                                }
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                when {
                                    navState.isProjectingMap -> "Rendering..."
                                    isUploading -> "Stop (${((uploadProgress ?: 0f) * 100).toInt()}%)"
                                    uploadFailed -> "Retry Mini-Map"
                                    else -> "Project Mini-Map (0x26)"
                                },
                                maxLines = 1
                            )
                        }
                        uploadStatus?.let { st ->
                            Text(
                                st,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uploadFailed) CoralPrimary else TealPrimary
                            )
                        }
                        navState.statusMessage?.let { msg ->
                            Text(
                                msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(Modifier.height(6.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("1-Second Vector Map (Fast Sync)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = navState.fastVectorMapEnabled, onCheckedChange = viewModel::setFastVectorMapEnabled)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Wake Before Turn (<300m, 0xC5)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = navState.autoWakeNearTurn, onCheckedChange = viewModel::setAutoWakeNearTurn)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Turn-by-Turn Wrist Alerts (0xC5)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = navState.turnAlertsEnabled, onCheckedChange = viewModel::setTurnAlertsEnabled)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Project Mini-Map on Turn (0x26)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = navState.autoMiniMapEnabled, onCheckedChange = viewModel::setAutoMiniMapEnabled)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Restore Watch Face on Stop", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = navState.restoreFaceAfterNav, onCheckedChange = viewModel::setRestoreFaceAfterNav)
                }
                if (navState.hasLastWatchFace) {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { viewModel.restoreLastWatchFaceNow() },
                        enabled = !(uploadProgress != null && uploadProgress!! < 1f && !uploadFailed),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Restore Last Used Watch Face")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Google Maps Notification Bridge (0xC5)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = navState.gmapsBridgeEnabled, onCheckedChange = viewModel::setGmapsBridgeEnabled)
                }
            }
        }
    }
}
