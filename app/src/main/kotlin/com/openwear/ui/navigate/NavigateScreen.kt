package com.openwear.ui.navigate

import android.Manifest
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.openwear.navigation.TravelMode
import com.openwear.ui.components.StatCard
import com.openwear.ui.theme.*
import com.openwear.viewmodel.NavigateViewModel
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import kotlin.math.roundToInt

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
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }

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
                    IconButton(onClick = { viewModel.refreshLocation() }) {
                        Icon(Icons.Default.MyLocation, contentDescription = "Center GPS", tint = TealPrimary)
                    }
                }
            }
        }

        // Search + Travel Mode
        item {
            StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search destination (OpenStreetMap)...") },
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

        // Active Turn-by-Turn Card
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
                }
            }
        }

        // Embedded OpenStreetMap View
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        MapView(ctx).apply {
                            setTileSource(TileSourceFactory.MAPNIK)
                            setMultiTouchControls(true)
                            controller.setZoom(15.5)
                        }
                    },
                    update = { mapView ->
                        mapView.overlays.clear()
                        val cur = navState.currentLocation
                        if (cur != null) {
                            val pt = GeoPoint(cur.lat, cur.lon)
                            mapView.controller.setCenter(pt)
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
                                outlinePaint.strokeWidth = 10f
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
                    Text("Google Maps Notification Bridge (0xC5)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = navState.gmapsBridgeEnabled, onCheckedChange = viewModel::setGmapsBridgeEnabled)
                }
            }
        }
    }
}
