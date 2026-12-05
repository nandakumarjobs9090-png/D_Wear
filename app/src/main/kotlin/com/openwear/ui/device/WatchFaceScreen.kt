package com.openwear.ui.device

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.openwear.ble.ClockPosition
import com.openwear.ble.DigitFontStyle
import com.openwear.ble.PhotoFilterMode
import com.openwear.ble.WatchFaceLayout
import com.openwear.ble.WatchFaceStyle
import com.openwear.ui.components.StatCard
import com.openwear.ui.theme.*
import com.openwear.viewmodel.WatchFaceViewModel
import kotlinx.coroutines.delay

@Composable
fun WatchFaceScreen(
    viewModel: WatchFaceViewModel = hiltViewModel(),
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val uploadProgress by viewModel.uploadProgress.collectAsState()
    val uploadStatus by viewModel.uploadStatus.collectAsState()

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.setCustomImageUri(it) }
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 100.dp, top = 8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    "Watch Face Studio (360×360)",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        // Live circular dial preview (true-to-watch 360x360 composite; drag to pan photo)
        item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(224.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(4.dp, TealPrimary.copy(alpha = 0.6f), CircleShape)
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
                    val bmp = uiState.previewFrames.getOrNull(frameIdx)
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Watch Face Preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("Pick a photo or preset", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Photo & GIF Editor (shown when Custom Photo / GIF is active)
        if (uiState.selectedStyle == WatchFaceStyle.PHOTO) {
            val cfg = uiState.photoConfig
            item {
                StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Photo / GIF Editor", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                viewModel.updatePhotoConfig { it.copy(rotationDeg = (it.rotationDeg + 90) % 360) }
                            }) { Text("Rotate 90°") }
                            TextButton(onClick = {
                                viewModel.updatePhotoConfig { com.openwear.ble.PhotoEditorConfig() }
                            }) { Text("Reset") }
                        }
                    }
                    Text("Drag preview to pan • Zoom: ${"%.1f".format(cfg.zoom)}×", style = MaterialTheme.typography.bodySmall)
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

                    Spacer(Modifier.height(6.dp))
                    Text("Filter", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PhotoFilterMode.entries.forEach { f ->
                            FilterChip(
                                selected = cfg.filter == f,
                                onClick = { viewModel.updatePhotoConfig { it.copy(filter = f) } },
                                label = { Text(f.label, maxLines = 1) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DigitFontStyle.entries.forEach { fs ->
                            FilterChip(
                                selected = cfg.fontStyle == fs,
                                onClick = { viewModel.updatePhotoConfig { it.copy(fontStyle = fs) } },
                                label = { Text(fs.label, maxLines = 1) }
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("Widgets & Effects", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = cfg.showDate, onClick = { viewModel.updatePhotoConfig { it.copy(showDate = !it.showDate) } }, label = { Text("Date") })
                        FilterChip(selected = cfg.showSteps, onClick = { viewModel.updatePhotoConfig { it.copy(showSteps = !it.showSteps) } }, label = { Text("Steps") })
                        FilterChip(selected = cfg.showHeart, onClick = { viewModel.updatePhotoConfig { it.copy(showHeart = !it.showHeart) } }, label = { Text("HR") })
                        FilterChip(selected = cfg.showBattery, onClick = { viewModel.updatePhotoConfig { it.copy(showBattery = !it.showBattery) } }, label = { Text("Bat") })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = cfg.vignette, onClick = { viewModel.updatePhotoConfig { it.copy(vignette = !it.vignette) } }, label = { Text("Vignette") })
                        FilterChip(selected = cfg.showTicks, onClick = { viewModel.updatePhotoConfig { it.copy(showTicks = !it.showTicks) } }, label = { Text("Ticks") })
                    }
                }
            }
        } else if (uiState.selectedStyle.isAnimated) {
            // Digital layout selector for animated presets
            item {
                StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text("Digital Layout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WatchFaceLayout.entries.forEach { layout ->
                            val selected = uiState.selectedLayout == layout
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.selectLayout(layout) },
                                label = { Text(layout.label, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Photo / GIF picker
        item {
            StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("Custom Photo / Animated GIF", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Choose Picture or GIF from Phone")
                }
            }
        }

        // Watch Face Store (Static luxury & digital presets)
        item {
            StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("Watch Face Store", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WatchFaceStyle.entries.filter { !it.isAnimated && it != WatchFaceStyle.PHOTO }.forEach { style ->
                        val selected = uiState.selectedStyle == style
                        OutlinedButton(
                            onClick = { viewModel.selectStyle(style) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) TealPrimary.copy(alpha = 0.14f) else Color.Transparent
                            )
                        ) {
                            Text(style.label, color = if (selected) TealPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        // Animated presets
        item {
            StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("Animated Watch Faces", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WatchFaceStyle.entries.filter { it.isAnimated }.forEach { style ->
                        val selected = uiState.selectedStyle == style
                        OutlinedButton(
                            onClick = { viewModel.selectStyle(style) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) TealPrimary.copy(alpha = 0.14f) else Color.Transparent
                            )
                        ) {
                            Text(style.label, color = if (selected) TealPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        // Accent color
        item {
            StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("Accent Color", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    accentOptions.forEach { c ->
                        val selected = uiState.accentColor == c
                        Box(
                            modifier = Modifier
                                .size(34.dp)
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

        // Upload & Save Preview buttons
        item {
            StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = viewModel::uploadToWatch,
                        enabled = !uiState.isBuilding && (uploadProgress == null || uploadProgress == 1f),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(if (uiState.isBuilding) "Building..." else "Upload to Watch")
                    }
                    OutlinedButton(
                        onClick = { viewModel.savePreviewImage(frameIdx) },
                        enabled = uiState.previewFrames.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save PNG")
                    }
                }
                uploadProgress?.let { p ->
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                }
                uploadStatus?.let { st ->
                    Spacer(Modifier.height(6.dp))
                    Text(st, style = MaterialTheme.typography.bodySmall, color = TealPrimary)
                }
                uiState.saveStatus?.let { msg ->
                    Spacer(Modifier.height(4.dp))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = BluePrimary)
                }
            }
        }
    }
}
