package com.openwear.ui.device

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.openwear.ble.ClockPosition
import com.openwear.ble.DigitFontStyle
import com.openwear.ble.PhotoEditorConfig
import com.openwear.ble.PhotoFilterMode
import com.openwear.ble.WatchFaceLayout
import com.openwear.ble.WatchFaceStyle
import com.openwear.ui.components.StatCard
import com.openwear.ui.theme.*
import com.openwear.viewmodel.SavedWatchFace
import com.openwear.viewmodel.WatchFaceViewModel
import kotlinx.coroutines.delay

private enum class StudioCategory(val label: String) {
    STORE("Store"),
    ONLINE("Online"),
    ANIMATED("Animated"),
    PHOTO_GIF("Photo")
}

private enum class PhotoEditorTab(val label: String) {
    CROP_FILTER("Crop & Filter"),
    CLOCK_FONT("Clock & Font"),
    WIDGETS("Widgets")
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun WatchFaceScreen(
    viewModel: WatchFaceViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val uploadProgress by viewModel.uploadProgress.collectAsState()
    val uploadStatus by viewModel.uploadStatus.collectAsState()
    val uploadFailed by viewModel.uploadFailed.collectAsState()

    var selectedCategory by remember(uiState.selectedStyle) {
        mutableStateOf(
            when {
                uiState.selectedStyle == WatchFaceStyle.PHOTO -> StudioCategory.PHOTO_GIF
                uiState.selectedStyle.isAnimated -> StudioCategory.ANIMATED
                else -> StudioCategory.STORE
            }
        )
    }
    var photoTab by remember { mutableStateOf(PhotoEditorTab.CROP_FILTER) }
    var presetDropdownExpanded by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<SavedWatchFace?>(null) }
    var renameDraft by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            selectedCategory = StudioCategory.PHOTO_GIF
            viewModel.setCustomImageUri(it)
        }
    }

    val binPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.importBinWatchFace(it) }
    }

    var frameIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(uiState.previewFrames, uiState.gifDelayMs) {
        frameIdx = 0
        while (uiState.previewFrames.size > 1) {
            delay(if (uiState.selectedStyle == WatchFaceStyle.PHOTO) uiState.gifDelayMs.toLong() else 150L)
            frameIdx = (frameIdx + 1) % uiState.previewFrames.size
        }
    }

    val accentOptions = listOf(
        AndroidColor.parseColor("#00BFA5"),
        AndroidColor.WHITE,
        AndroidColor.parseColor("#FF5252"),
        AndroidColor.parseColor("#FFD54F"),
        AndroidColor.parseColor("#448AFF")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 1. Pinned Top Bar + Always-Visible Circular Preview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                "Watch Face Studio",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.weight(1f))
            Text(
                uiState.estimatedBinKb?.let { "$it / 1024 KB" } ?: "360×360",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(172.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .border(3.dp, TealPrimary.copy(alpha = 0.65f), CircleShape)
                    .pointerInput(uiState.selectedStyle) {
                        if (uiState.selectedStyle == WatchFaceStyle.PHOTO) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                viewModel.updatePhotoConfig { cfg ->
                                    cfg.copy(
                                        panX = (cfg.panX + dragAmount.x / 180f).coerceIn(-1f, 1f),
                                        panY = (cfg.panY + dragAmount.y / 180f).coerceIn(-1f, 1f)
                                    )
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val bmp = if (selectedCategory == StudioCategory.ONLINE) {
                    uiState.remotePreviewBitmap
                } else {
                    uiState.previewFrames.getOrNull(frameIdx)
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Watch Face Preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        if (selectedCategory == StudioCategory.ONLINE) "Loading preview..." else "Pick a photo or preset",
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // 2. Scrollable Compact Controls
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            // Recent / Saved Photo & GIF Faces Strip (Tap = 1-Click Upload, Hold = Pin / Rename / Edit / Share / Day-Night / Delete)
            if (uiState.savedFaces.isNotEmpty()) {
                item {
                    RecentFacesSection(
                        faces = uiState.savedFaces,
                        dayFaceId = uiState.dayFaceId,
                        nightFaceId = uiState.nightFaceId,
                        autoDayNight = uiState.autoDayNightEnabled,
                        onAutoDayNightChange = viewModel::setAutoDayNightEnabled,
                        onUploadFace = { viewModel.uploadSavedFace(it) },
                        onEditFace = { face ->
                            viewModel.editSavedFace(face) { isPhoto ->
                                selectedCategory = when {
                                    isPhoto -> StudioCategory.PHOTO_GIF
                                    face.style.isAnimated -> StudioCategory.ANIMATED
                                    else -> StudioCategory.STORE
                                }
                            }
                        },
                        onDeleteFace = { viewModel.deleteSavedFace(it.id) },
                        onPinFace = { viewModel.togglePinSavedFace(it.id) },
                        onRenameRequest = { face ->
                            renameTarget = face
                            renameDraft = face.name
                        },
                        onShareBin = { viewModel.shareSavedFaceBin(it) },
                        onSetDay = { viewModel.setAsDayFace(it.id) },
                        onSetNight = { viewModel.setAsNightFace(it.id) }
                    )
                }
            }

            // Category Switcher + Preset Dropdown / Photo Picker
            item {
                StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StudioCategory.entries.forEach { cat ->
                            val selected = selectedCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    selectedCategory = cat
                                    when (cat) {
                                        StudioCategory.STORE -> {
                                            if (uiState.selectedStyle.isAnimated || uiState.selectedStyle == WatchFaceStyle.PHOTO) {
                                                viewModel.selectStyle(WatchFaceStyle.METAL_157_CYAN)
                                            }
                                        }
                                        StudioCategory.ONLINE -> {
                                            viewModel.loadRemoteCatalog()
                                        }
                                        StudioCategory.ANIMATED -> {
                                            if (!uiState.selectedStyle.isAnimated) {
                                                viewModel.selectStyle(WatchFaceStyle.STATIC_POWER)
                                            }
                                        }
                                        StudioCategory.PHOTO_GIF -> {
                                            if (uiState.selectedStyle != WatchFaceStyle.PHOTO) {
                                                viewModel.selectStyle(WatchFaceStyle.PHOTO)
                                            }
                                        }
                                    }
                                },
                                label = { Text(cat.label, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    when (selectedCategory) {
                        StudioCategory.STORE, StudioCategory.ANIMATED -> {
                            val styles = WatchFaceStyle.entries.filter {
                                if (selectedCategory == StudioCategory.ANIMATED) it.isAnimated
                                else !it.isAnimated && it != WatchFaceStyle.PHOTO
                            }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { presetDropdownExpanded = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        uiState.selectedStyle.label,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select preset")
                                }
                                DropdownMenu(
                                    expanded = presetDropdownExpanded,
                                    onDismissRequest = { presetDropdownExpanded = false }
                                ) {
                                    styles.forEach { style ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    style.label,
                                                    fontWeight = if (style == uiState.selectedStyle) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (style == uiState.selectedStyle) TealPrimary else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            onClick = {
                                                viewModel.selectStyle(style)
                                                presetDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            if (selectedCategory == StudioCategory.ANIMATED) {
                                Spacer(Modifier.height(10.dp))
                                Text("Digital Layout", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    WatchFaceLayout.entries.forEach { layout ->
                                        FilterChip(
                                            selected = uiState.selectedLayout == layout,
                                            onClick = { viewModel.selectLayout(layout) },
                                            label = { Text(layout.label, maxLines = 1) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        StudioCategory.ONLINE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "GitHub Digital Faces (${uiState.remoteFaces.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { viewModel.loadRemoteCatalog(forceRefresh = true) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Online Faces", modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            when {
                                uiState.remoteLoading -> {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Loading watch faces from GitHub...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                uiState.remoteError != null -> {
                                    Text(
                                        uiState.remoteError ?: "Network error",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CoralPrimary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    OutlinedButton(onClick = { viewModel.loadRemoteCatalog(forceRefresh = true) }) {
                                        Text("Retry")
                                    }
                                }
                                uiState.remoteFaces.isEmpty() -> {
                                    Text(
                                        "No online watch faces found.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                else -> {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(uiState.remoteFaces, key = { it.id }) { face ->
                                            val isSelected = uiState.selectedRemoteFace?.id == face.id
                                            val thumb = uiState.remoteThumbnails[face.id]
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(84.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (isSelected) TealPrimary.copy(alpha = 0.14f)
                                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                                    )
                                                    .border(
                                                        width = if (isSelected) 2.dp else 1.dp,
                                                        color = if (isSelected) TealPrimary else Color.Transparent,
                                                        shape = RoundedCornerShape(12.dp)
                                                    )
                                                    .clickable { viewModel.selectRemoteFace(face) }
                                                    .padding(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (thumb != null) {
                                                        Image(
                                                            bitmap = thumb.asImageBitmap(),
                                                            contentDescription = face.name,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    } else {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(20.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    face.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    uiState.selectedRemoteFace?.let { sel ->
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            "${sel.name} • ${sel.sizeBytes / 1024} KB • ${sel.fields}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        StudioCategory.PHOTO_GIF -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Photo / GIF", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { binPicker.launch(arrayOf("application/octet-stream", "*/*")) },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.FileOpen, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Import .bin", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Compact 3-Tab Photo / GIF Editor
            if (selectedCategory == StudioCategory.PHOTO_GIF && uiState.selectedStyle == WatchFaceStyle.PHOTO) {
                val cfg = uiState.photoConfig
                item {
                    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PhotoEditorTab.entries.forEach { tab ->
                                FilterChip(
                                    selected = photoTab == tab,
                                    onClick = { photoTab = tab },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        when (photoTab) {
                            PhotoEditorTab.CROP_FILTER -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Drag preview to pan", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = {
                                            viewModel.updatePhotoConfig { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) }
                                        }) { Text("Rotate 90°") }
                                        TextButton(onClick = {
                                            viewModel.updatePhotoConfig { PhotoEditorConfig() }
                                        }) { Text("Reset") }
                                    }
                                }
                                Text("Zoom: ${"%.1f".format(cfg.zoom)}×", style = MaterialTheme.typography.bodySmall)
                                Slider(
                                    value = cfg.zoom,
                                    onValueChange = { z -> viewModel.updatePhotoConfig { it.copy(zoom = z) } },
                                    valueRange = 1f..3f
                                )
                                Text("Background Dim: ${cfg.dimPercent}%", style = MaterialTheme.typography.bodySmall)
                                Slider(
                                    value = cfg.dimPercent.toFloat(),
                                    onValueChange = { d -> viewModel.updatePhotoConfig { it.copy(dimPercent = d.toInt()) } },
                                    valueRange = 0f..70f
                                )
                                if (uiState.isMultiFramePhoto) {
                                    Text("GIF Speed: ${uiState.gifDelayMs} ms/frame", style = MaterialTheme.typography.bodySmall)
                                    Slider(
                                        value = uiState.gifDelayMs.toFloat(),
                                        onValueChange = { ms -> viewModel.setGifDelayMs(ms.toInt()) },
                                        valueRange = 80f..400f
                                    )
                                }
                                Text("Filter", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PhotoFilterMode.entries.forEach { f ->
                                        FilterChip(
                                            selected = cfg.filter == f,
                                            onClick = { viewModel.updatePhotoConfig { it.copy(filter = f) } },
                                            label = { Text(f.label, maxLines = 1) }
                                        )
                                    }
                                }
                            }

                            PhotoEditorTab.CLOCK_FONT -> {
                                Text("Clock Position", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ClockPosition.entries.forEach { pos ->
                                        FilterChip(
                                            selected = cfg.clockPosition == pos,
                                            onClick = { viewModel.updatePhotoConfig { it.copy(clockPosition = pos) } },
                                            label = { Text(pos.label) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("Digit Style", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DigitFontStyle.entries.forEach { fs ->
                                        FilterChip(
                                            selected = cfg.fontStyle == fs,
                                            onClick = { viewModel.updatePhotoConfig { it.copy(fontStyle = fs) } },
                                            label = { Text(fs.label, maxLines = 1) }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Clock Color", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        accentOptions.forEach { c ->
                                            val sel = cfg.clockColor == c
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(c))
                                                    .border(if (sel) 2.5.dp else 1.dp, if (sel) TealPrimary else Color.Gray, CircleShape)
                                                    .clickable { viewModel.updatePhotoConfig { it.copy(clockColor = c) } }
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                FilterChip(
                                    selected = cfg.use12Hour,
                                    onClick = { viewModel.updatePhotoConfig { it.copy(use12Hour = !it.use12Hour) } },
                                    label = { Text(if (cfg.use12Hour) "12-Hour Preview" else "24-Hour Preview") }
                                )
                            }

                            PhotoEditorTab.WIDGETS -> {
                                Text("Widgets & Effects", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = cfg.showDate, onClick = { viewModel.updatePhotoConfig { it.copy(showDate = !it.showDate) } }, label = { Text("Date") })
                                    FilterChip(selected = cfg.showSteps, onClick = { viewModel.updatePhotoConfig { it.copy(showSteps = !it.showSteps) } }, label = { Text("Steps") })
                                    FilterChip(selected = cfg.showHeart, onClick = { viewModel.updatePhotoConfig { it.copy(showHeart = !it.showHeart) } }, label = { Text("HR") })
                                    FilterChip(selected = cfg.showBattery, onClick = { viewModel.updatePhotoConfig { it.copy(showBattery = !it.showBattery) } }, label = { Text("Bat") })
                                    FilterChip(selected = cfg.vignette, onClick = { viewModel.updatePhotoConfig { it.copy(vignette = !it.vignette) } }, label = { Text("Vignette") })
                                    FilterChip(selected = cfg.showTicks, onClick = { viewModel.updatePhotoConfig { it.copy(showTicks = !it.showTicks) } }, label = { Text("Ticks") })
                                }
                            }
                        }
                    }
                }
            }

            // Accent Color (not used for pre-rendered Online dials)
            if (selectedCategory != StudioCategory.ONLINE) {
                item {
                    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Accent Color", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                accentOptions.forEach { c ->
                                    val selected = uiState.accentColor == c
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(c))
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) TealPrimary else Color.Gray,
                                                shape = CircleShape
                                            )
                                            .clickable { viewModel.selectAccentColor(c) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Pinned Bottom Action Bar with Smart Upload / Stop / Retry Button
        Surface(
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                val isUploading = uploadProgress != null && uploadProgress!! < 1f && !uploadFailed
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            when {
                                isUploading -> viewModel.cancelUpload()
                                selectedCategory == StudioCategory.ONLINE ->
                                    uiState.selectedRemoteFace?.let { viewModel.uploadRemoteFace(it) }
                                else -> viewModel.uploadToWatch()
                            }
                        },
                        enabled = !uiState.isBuilding &&
                            (selectedCategory != StudioCategory.ONLINE || uiState.selectedRemoteFace != null),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                isUploading -> CoralPrimary
                                uploadFailed -> OrangePrimary
                                else -> TealPrimary
                            }
                        ),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        when {
                            uiState.isBuilding -> Text("Building...")
                            isUploading -> {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Stop (${((uploadProgress ?: 0f) * 100).toInt()}%)")
                            }
                            uploadFailed -> {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry Upload")
                            }
                            else -> {
                                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Upload to Watch")
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { viewModel.savePreviewImage(frameIdx) },
                        enabled = selectedCategory != StudioCategory.ONLINE && uiState.previewFrames.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save PNG")
                    }
                }
                uploadProgress?.let { p ->
                    if (!uploadFailed) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                    }
                }
                uploadStatus?.let { st ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        st,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uploadFailed) CoralPrimary else TealPrimary
                    )
                }
                uiState.saveStatus?.let { msg ->
                    Spacer(Modifier.height(2.dp))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = BluePrimary)
                }
            }
        }
    }

    renameTarget?.let { face ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Watch Face") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    singleLine = true,
                    label = { Text("Name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameSavedFace(face.id, renameDraft)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentFacesSection(
    faces: List<SavedWatchFace>,
    dayFaceId: String?,
    nightFaceId: String?,
    autoDayNight: Boolean,
    onAutoDayNightChange: (Boolean) -> Unit,
    onUploadFace: (SavedWatchFace) -> Unit,
    onEditFace: (SavedWatchFace) -> Unit,
    onDeleteFace: (SavedWatchFace) -> Unit,
    onPinFace: (SavedWatchFace) -> Unit,
    onRenameRequest: (SavedWatchFace) -> Unit,
    onShareBin: (SavedWatchFace) -> Unit,
    onSetDay: (SavedWatchFace) -> Unit,
    onSetNight: (SavedWatchFace) -> Unit
) {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Recent Photo & GIF Faces", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "Tap: Upload • Hold: Options",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(faces, key = { it.id }) { face ->
                var menuExpanded by remember { mutableStateOf(false) }
                Box {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(68.dp)
                            .combinedClickable(
                                onClick = { onUploadFace(face) },
                                onLongClick = { menuExpanded = true }
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Color.Black)
                                .border(
                                    width = if (face.isPinned) 2.5.dp else 2.dp,
                                    color = if (face.isPinned) OrangePrimary else TealPrimary.copy(alpha = 0.5f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            face.previewBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = face.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (face.isPinned) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(OrangePrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = "Pinned",
                                        tint = Color.White,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            face.name,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (face.isPinned) "Unpin" else "Pin to Front") },
                            leadingIcon = { Icon(Icons.Default.PushPin, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onPinFace(face)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRenameRequest(face)
                            }
                        )
                        if (!face.isImportedBin) {
                            DropdownMenuItem(
                                text = { Text("Edit") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onEditFace(face)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Share .bin") },
                            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onShareBin(face)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (dayFaceId == face.id) "Unset Day Face" else "Set as Day Face") },
                            leadingIcon = { Icon(Icons.Default.WbSunny, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onSetDay(face)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (nightFaceId == face.id) "Unset Night Face" else "Set as Night Face") },
                            leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onSetNight(face)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = CoralPrimary) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = CoralPrimary) },
                            onClick = {
                                menuExpanded = false
                                onDeleteFace(face)
                            }
                        )
                    }
                }
            }
        }
        if (dayFaceId != null || nightFaceId != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto Day/Night Switch (7 AM / 8 PM)", style = MaterialTheme.typography.labelSmall)
                Switch(checked = autoDayNight, onCheckedChange = onAutoDayNightChange)
            }
        }
    }
}
