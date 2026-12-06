package com.openwear.viewmodel

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.openwear.data.repository.SettingsRepository
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Path
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.openwear.ble.BleManager
import com.openwear.ble.ClockPosition
import com.openwear.ble.DigitFontStyle
import com.openwear.ble.PhotoEditorConfig
import com.openwear.ble.PhotoFilterMode
import com.openwear.ble.PreviewTelemetry
import com.openwear.ble.WatchFaceBuilder
import com.openwear.ble.WatchFaceLayout
import com.openwear.ble.WatchFaceStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

data class RemoteWatchFace(
    val id: String,
    val name: String,
    val sizeBytes: Int,
    val fields: String,
    val previewUrl: String,
    val binUrl: String
)

data class SavedWatchFace(
    val id: String,
    val name: String,
    val style: WatchFaceStyle,
    val layout: WatchFaceLayout,
    val accentColor: Int,
    val gifDelayMs: Int,
    val photoConfig: PhotoEditorConfig,
    val isPhotoOrGif: Boolean,
    val isPinned: Boolean = false,
    val isImportedBin: Boolean = false,
    val timestamp: Long,
    val previewBitmap: Bitmap?
)

data class WatchFaceUiState(
    val selectedStyle: WatchFaceStyle = WatchFaceStyle.METAL_157_CYAN,
    val selectedLayout: WatchFaceLayout = WatchFaceLayout.DIGITAL_DASHBOARD,
    val accentColor: Int = AndroidColor.parseColor("#00BFA5"),
    val photoConfig: PhotoEditorConfig = PhotoEditorConfig(),
    val gifDelayMs: Int = 150,
    val isMultiFramePhoto: Boolean = false,
    val previewFrames: List<Bitmap> = emptyList(),
    val isBuilding: Boolean = false,
    val saveStatus: String? = null,
    val estimatedBinKb: Int? = null,
    val savedFaces: List<SavedWatchFace> = emptyList(),
    val dayFaceId: String? = null,
    val nightFaceId: String? = null,
    val autoDayNightEnabled: Boolean = false,
    val remoteFaces: List<RemoteWatchFace> = emptyList(),
    val remoteThumbnails: Map<String, Bitmap> = emptyMap(),
    val remoteLoading: Boolean = false,
    val remoteError: String? = null,
    val selectedRemoteFace: RemoteWatchFace? = null,
    val remotePreviewBitmap: Bitmap? = null
)

@HiltViewModel
class WatchFaceViewModel @Inject constructor(
    private val bleManager: BleManager,
    private val settings: SettingsRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(WatchFaceUiState())
    val uiState: StateFlow<WatchFaceUiState> = _uiState.asStateFlow()

    val uploadProgress: StateFlow<Float?> = bleManager.dialUploadProgress
    val uploadStatus: StateFlow<String?> = bleManager.dialUploadStatus
    val uploadFailed: StateFlow<Boolean> = bleManager.dialUploadFailed

    private var customFrames: List<Bitmap> = emptyList()
    private val remoteThumbCache = ConcurrentHashMap<String, Bitmap>()

    companion object {
        private const val REMOTE_BASE_URL =
            "https://raw.githubusercontent.com/nandakumarjobs9090-png/D_Wear_Faces/main"
    }

    private val watchfacesDir: File
        get() = File(context.filesDir, "watchfaces").apply { mkdirs() }

    init {
        refreshPreview()
        loadSavedFaces()
        viewModelScope.launch {
            settings.dayWatchFaceId.collect { id -> _uiState.value = _uiState.value.copy(dayFaceId = id) }
        }
        viewModelScope.launch {
            settings.nightWatchFaceId.collect { id -> _uiState.value = _uiState.value.copy(nightFaceId = id) }
        }
        viewModelScope.launch {
            settings.autoDayNightFace.collect { en -> _uiState.value = _uiState.value.copy(autoDayNightEnabled = en) }
        }
    }

    fun cancelUpload() {
        bleManager.cancelWatchFaceUpload()
    }

    fun selectStyle(style: WatchFaceStyle) {
        _uiState.value = _uiState.value.copy(
            selectedStyle = style,
            selectedLayout = style.defaultLayout
        )
        refreshPreview()
    }

    fun selectLayout(layout: WatchFaceLayout) {
        _uiState.value = _uiState.value.copy(selectedLayout = layout)
        refreshPreview()
    }

    fun selectAccentColor(color: Int) {
        _uiState.value = _uiState.value.copy(accentColor = color)
        refreshPreview()
    }

    fun updatePhotoConfig(transform: (PhotoEditorConfig) -> PhotoEditorConfig) {
        _uiState.value = _uiState.value.copy(photoConfig = transform(_uiState.value.photoConfig))
        refreshPreview()
    }

    fun setGifDelayMs(ms: Int) {
        _uiState.value = _uiState.value.copy(gifDelayMs = ms.coerceIn(80, 450))
    }

    fun setCustomImageUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val frames = WatchFaceBuilder.decodeUriFrames(context, uri, maxFrames = 8)
            if (frames.isNotEmpty()) {
                customFrames = frames
                _uiState.value = _uiState.value.copy(
                    selectedStyle = WatchFaceStyle.PHOTO,
                    selectedLayout = WatchFaceLayout.COMPACT_PHOTO,
                    isMultiFramePhoto = frames.size > 1
                )
                refreshPreview()
            }
        }
    }

    private fun refreshPreview() {
        val st = _uiState.value
        viewModelScope.launch(Dispatchers.Default) {
            val rawFrames = when {
                st.selectedStyle == WatchFaceStyle.PHOTO && customFrames.isNotEmpty() -> customFrames
                st.selectedStyle == WatchFaceStyle.PHOTO -> emptyList()
                st.selectedStyle.isAnimated -> WatchFaceBuilder.generateAnimatedPresetFrames(st.selectedStyle, st.accentColor, frameCount = 8)
                else -> listOf(WatchFaceBuilder.renderPresetFrame(st.selectedStyle, 0, st.accentColor, totalFrames = 1))
            }
            val telemetry = PreviewTelemetry(
                steps = bleManager.steps.value ?: 2963,
                heartRate = bleManager.heartRate.value ?: 76,
                battery = bleManager.battery.value ?: 85
            )
            val composited = if (rawFrames.isEmpty()) {
                emptyList()
            } else {
                rawFrames.map { frame ->
                    WatchFaceBuilder.renderPreviewComposite(
                        style = st.selectedStyle,
                        bgFrame = frame,
                        layout = st.selectedLayout,
                        accentColor = st.accentColor,
                        photoConfig = if (st.selectedStyle == WatchFaceStyle.PHOTO) st.photoConfig else null,
                        telemetry = telemetry
                    )
                }
            }
            _uiState.value = _uiState.value.copy(previewFrames = composited)
        }
    }

    fun uploadToWatch() {
        val st = _uiState.value
        viewModelScope.launch(Dispatchers.Default) {
            _uiState.value = _uiState.value.copy(isBuilding = true)
            val bin = when {
                st.selectedStyle == WatchFaceStyle.PHOTO && customFrames.size > 1 ->
                    WatchFaceBuilder.buildAnimatedDial(
                        customFrames,
                        frameDelayMs = st.gifDelayMs,
                        accentColor = st.accentColor,
                        layout = st.selectedLayout,
                        style = st.selectedStyle,
                        photoConfig = st.photoConfig
                    )
                st.selectedStyle == WatchFaceStyle.PHOTO && customFrames.size == 1 ->
                    WatchFaceBuilder.buildPhotoDial(
                        customFrames.first(),
                        accentColor = st.accentColor,
                        layout = st.selectedLayout,
                        style = st.selectedStyle,
                        photoConfig = st.photoConfig
                    )
                st.selectedStyle == WatchFaceStyle.PHOTO ->
                    WatchFaceBuilder.buildAnimatedDial(
                        WatchFaceBuilder.generateAnimatedPresetFrames(WatchFaceStyle.NEON_PULSE, st.accentColor),
                        accentColor = st.accentColor,
                        layout = st.selectedLayout,
                        style = WatchFaceStyle.NEON_PULSE
                    )
                st.selectedStyle.isAnimated -> {
                    val frames = WatchFaceBuilder.generateAnimatedPresetFrames(st.selectedStyle, st.accentColor, frameCount = 8)
                    WatchFaceBuilder.buildAnimatedDial(frames, frameDelayMs = 150, accentColor = st.accentColor, layout = st.selectedLayout, style = st.selectedStyle)
                }
                else -> {
                    val frame = WatchFaceBuilder.renderPresetFrame(st.selectedStyle, 0, st.accentColor, totalFrames = 1)
                    WatchFaceBuilder.buildPhotoDial(frame, accentColor = st.accentColor, layout = st.selectedLayout, style = st.selectedStyle)
                }
            }
            _uiState.value = _uiState.value.copy(
                isBuilding = false,
                estimatedBinKb = bin.size / 1024
            )
            saveUploadedFaceToHistory(st, bin)
            bleManager.uploadWatchFace(bin)
        }
    }

    fun uploadSavedFace(face: SavedWatchFace) {
        viewModelScope.launch(Dispatchers.IO) {
            val binFile = File(File(watchfacesDir, face.id), "dial.bin")
            if (binFile.exists()) {
                val bin = binFile.readBytes()
                bleManager.uploadWatchFace(bin)
            }
        }
    }

    fun editSavedFace(face: SavedWatchFace, onLoaded: (isPhotoOrGif: Boolean) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(watchfacesDir, face.id)
            val loadedFrames = if (face.isPhotoOrGif) {
                dir.listFiles { f -> f.name.startsWith("frame_") && f.name.endsWith(".png") }
                    ?.sortedBy { it.name }
                    ?.mapNotNull { BitmapFactory.decodeFile(it.absolutePath) }
                    ?: emptyList()
            } else {
                emptyList()
            }
            customFrames = loadedFrames
            _uiState.value = _uiState.value.copy(
                selectedStyle = face.style,
                selectedLayout = face.layout,
                accentColor = face.accentColor,
                gifDelayMs = face.gifDelayMs,
                photoConfig = face.photoConfig,
                isMultiFramePhoto = loadedFrames.size > 1,
                saveStatus = "Loaded '${face.name}' for editing"
            )
            refreshPreview()
            withContext(Dispatchers.Main) {
                onLoaded(face.isPhotoOrGif || face.style == WatchFaceStyle.PHOTO)
            }
        }
    }

    fun deleteSavedFace(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            File(watchfacesDir, id).deleteRecursively()
            loadSavedFacesSync()
        }
    }

    fun renameSavedFace(id: String, newName: String) {
        val clean = newName.trim().take(24)
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val metaFile = File(File(watchfacesDir, id), "meta.json")
            if (metaFile.exists()) {
                val json = JSONObject(metaFile.readText())
                json.put("name", clean)
                metaFile.writeText(json.toString())
                loadSavedFacesSync()
            }
        }
    }

    fun togglePinSavedFace(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val metaFile = File(File(watchfacesDir, id), "meta.json")
            if (metaFile.exists()) {
                val json = JSONObject(metaFile.readText())
                json.put("isPinned", !json.optBoolean("isPinned", false))
                metaFile.writeText(json.toString())
                loadSavedFacesSync()
            }
        }
    }

    fun setAsDayFace(id: String) {
        settings.setDayWatchFaceId(if (settings.dayWatchFaceId.value == id) null else id)
    }

    fun setAsNightFace(id: String) {
        settings.setNightWatchFaceId(if (settings.nightWatchFaceId.value == id) null else id)
    }

    fun setAutoDayNightEnabled(enabled: Boolean) {
        settings.setAutoDayNightFace(enabled)
    }

    fun importBinWatchFace(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
                if (bytes.size > 1_048_576) {
                    _uiState.value = _uiState.value.copy(saveStatus = "Imported .bin exceeds 1024 KB watch limit")
                    return@runCatching
                }
                val now = System.currentTimeMillis()
                val dir = File(watchfacesDir, "wf_$now").apply { mkdirs() }
                File(dir, "dial.bin").writeBytes(bytes)
                val meta = JSONObject().apply {
                    put("name", "Imported .bin")
                    put("style", WatchFaceStyle.PHOTO.name)
                    put("layout", WatchFaceLayout.COMPACT_PHOTO.name)
                    put("accentColor", AndroidColor.parseColor("#00BFA5"))
                    put("gifDelayMs", 150)
                    put("isPhotoOrGif", false)
                    put("isImportedBin", true)
                    put("timestamp", now)
                }
                File(dir, "meta.json").writeText(meta.toString())
                loadSavedFacesSync()
                _uiState.value = _uiState.value.copy(saveStatus = "Imported .bin (${bytes.size / 1024} KB) — uploading...")
                bleManager.uploadWatchFace(bytes)
            }
        }
    }

    fun shareSavedFaceBin(face: SavedWatchFace) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val src = File(File(watchfacesDir, face.id), "dial.bin")
                if (!src.exists()) return@runCatching
                val shareDir = File(context.cacheDir, "shared_faces").apply { mkdirs() }
                val safeName = face.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "dwear_face" }
                val dst = File(shareDir, "$safeName.bin")
                src.copyTo(dst, overwrite = true)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dst)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/octet-stream"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(Intent.createChooser(intent, "Share Watch Face (.bin)").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }

    private fun loadSavedFaces() {
        viewModelScope.launch(Dispatchers.IO) {
            loadSavedFacesSync()
        }
    }

    private fun loadSavedFacesSync() {
        val list = watchfacesDir.listFiles()?.filter { it.isDirectory }?.mapNotNull { dir ->
            runCatching {
                val metaFile = File(dir, "meta.json")
                val binFile = File(dir, "dial.bin")
                if (!metaFile.exists() || !binFile.exists()) return@runCatching null
                val json = JSONObject(metaFile.readText())
                val style = WatchFaceStyle.entries.find { it.name == json.optString("style") }
                    ?: WatchFaceStyle.METAL_157_CYAN
                val layout = WatchFaceLayout.entries.find { it.name == json.optString("layout") }
                    ?: style.defaultLayout
                val pc = PhotoEditorConfig(
                    panX = json.optDouble("panX", 0.0).toFloat(),
                    panY = json.optDouble("panY", 0.0).toFloat(),
                    zoom = json.optDouble("zoom", 1.0).toFloat(),
                    rotationDeg = json.optInt("rotationDeg", 0),
                    dimPercent = json.optInt("dimPercent", 15),
                    vignette = json.optBoolean("vignette", true),
                    filter = PhotoFilterMode.entries.find { it.name == json.optString("filter") } ?: PhotoFilterMode.ORIGINAL,
                    clockPosition = ClockPosition.entries.find { it.name == json.optString("clockPosition") } ?: ClockPosition.TOP,
                    fontStyle = DigitFontStyle.entries.find { it.name == json.optString("fontStyle") } ?: DigitFontStyle.BOLD,
                    showDate = json.optBoolean("showDate", true),
                    showSteps = json.optBoolean("showSteps", true),
                    showHeart = json.optBoolean("showHeart", false),
                    showBattery = json.optBoolean("showBattery", true),
                    showTicks = json.optBoolean("showTicks", false),
                    clockColor = json.optInt("clockColor", AndroidColor.WHITE),
                    use12Hour = json.optBoolean("use12Hour", false)
                )
                val isPhotoOrGif = json.optBoolean("isPhotoOrGif", false)
                val isImportedBin = json.optBoolean("isImportedBin", false)
                if (!isPhotoOrGif && !isImportedBin) return@runCatching null
                val previewFile = File(dir, "preview.png")
                val preview = if (previewFile.exists()) BitmapFactory.decodeFile(previewFile.absolutePath) else null
                SavedWatchFace(
                    id = dir.name,
                    name = json.optString("name", style.label),
                    style = style,
                    layout = layout,
                    accentColor = json.optInt("accentColor", AndroidColor.parseColor("#00BFA5")),
                    gifDelayMs = json.optInt("gifDelayMs", 150),
                    photoConfig = pc,
                    isPhotoOrGif = isPhotoOrGif,
                    isPinned = json.optBoolean("isPinned", false),
                    isImportedBin = isImportedBin,
                    timestamp = json.optLong("timestamp", dir.lastModified()),
                    previewBitmap = preview
                )
            }.getOrNull()
        }?.sortedWith(compareByDescending<SavedWatchFace> { it.isPinned }.thenByDescending { it.timestamp }) ?: emptyList()

        _uiState.value = _uiState.value.copy(savedFaces = list)
    }

    private fun saveUploadedFaceToHistory(st: WatchFaceUiState, bin: ByteArray) {
        // Save ONLY custom Photo & GIF watch faces (not Store or Animated presets)
        val isPhoto = st.selectedStyle == WatchFaceStyle.PHOTO && customFrames.isNotEmpty()
        if (!isPhoto) return
        runCatching {
            val now = System.currentTimeMillis()
            val id = "wf_$now"
            val dir = File(watchfacesDir, id).apply { mkdirs() }
            File(dir, "dial.bin").writeBytes(bin)

            st.previewFrames.firstOrNull()?.let { bmp ->
                FileOutputStream(File(dir, "preview.png")).use { os ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 90, os)
                }
            }

            customFrames.forEachIndexed { idx, frame ->
                FileOutputStream(File(dir, "frame_${"%02d".format(idx)}.png")).use { os ->
                    frame.compress(Bitmap.CompressFormat.PNG, 95, os)
                }
            }

            val displayName = when {
                isPhoto && customFrames.size > 1 -> "GIF (${customFrames.size}f)"
                isPhoto -> "Photo"
                else -> st.selectedStyle.label
            }
            val pc = st.photoConfig
            val meta = JSONObject().apply {
                put("name", displayName)
                put("style", st.selectedStyle.name)
                put("layout", st.selectedLayout.name)
                put("accentColor", st.accentColor)
                put("gifDelayMs", st.gifDelayMs)
                put("isPhotoOrGif", isPhoto)
                put("timestamp", now)
                put("panX", pc.panX.toDouble())
                put("panY", pc.panY.toDouble())
                put("zoom", pc.zoom.toDouble())
                put("rotationDeg", pc.rotationDeg)
                put("dimPercent", pc.dimPercent)
                put("vignette", pc.vignette)
                put("filter", pc.filter.name)
                put("clockPosition", pc.clockPosition.name)
                put("fontStyle", pc.fontStyle.name)
                put("showDate", pc.showDate)
                put("showSteps", pc.showSteps)
                put("showHeart", pc.showHeart)
                put("showBattery", pc.showBattery)
                put("showTicks", pc.showTicks)
                put("clockColor", pc.clockColor)
                put("use12Hour", pc.use12Hour)
                put("isPinned", false)
            }
            File(dir, "meta.json").writeText(meta.toString())

            // Keep most recent 20 saved watch faces
            watchfacesDir.listFiles()?.filter { it.isDirectory }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(20)
                ?.forEach { it.deleteRecursively() }

            loadSavedFacesSync()
        }
    }

    fun savePreviewImage(frameIndex: Int = 0) {
        val src = _uiState.value.previewFrames.getOrNull(frameIndex) ?: _uiState.value.previewFrames.firstOrNull() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Circular-mask to match the round 360x360 watch bezel
                val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val path = Path().apply {
                    addCircle(src.width / 2f, src.height / 2f, src.width / 2f, Path.Direction.CW)
                }
                canvas.clipPath(path)
                canvas.drawBitmap(src, 0f, 0f, null)

                val fileName = "DWear_WatchFace_${System.currentTimeMillis()}.png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/D Wear")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            out.compress(Bitmap.CompressFormat.PNG, 100, os)
                        }
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        context.contentResolver.update(uri, values, null, null)
                        _uiState.value = _uiState.value.copy(saveStatus = "Saved to Pictures/D Wear/$fileName")
                    }
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "D Wear").apply { mkdirs() }
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    _uiState.value = _uiState.value.copy(saveStatus = "Saved: ${file.absolutePath}")
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(saveStatus = "Save failed: ${e.message}")
            }
        }
    }

    fun loadRemoteCatalog(forceRefresh: Boolean = false) {
        val current = _uiState.value
        if (!forceRefresh && (current.remoteLoading || current.remoteFaces.isNotEmpty())) return
        _uiState.value = current.copy(remoteLoading = true, remoteError = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val jsonBytes = fetchRemoteBytes("$REMOTE_BASE_URL/catalog.json")
                val root = JSONObject(String(jsonBytes, Charsets.UTF_8))
                val arr = root.getJSONArray("faces")
                val faces = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val id = o.getString("id")
                        add(
                            RemoteWatchFace(
                                id = id,
                                name = o.optString("name", "Digital $id"),
                                sizeBytes = o.optInt("sizeBytes", 0),
                                fields = o.optString("fields", "HR,MIN"),
                                previewUrl = "$REMOTE_BASE_URL/${o.getString("preview")}",
                                binUrl = "$REMOTE_BASE_URL/${o.getString("bin")}"
                            )
                        )
                    }
                }
                val first = faces.firstOrNull()
                _uiState.value = _uiState.value.copy(
                    remoteFaces = faces,
                    remoteLoading = false,
                    selectedRemoteFace = _uiState.value.selectedRemoteFace ?: first
                )
                faces.forEach { face ->
                    launch(Dispatchers.IO) {
                        val bmp = loadOrFetchRemotePreview(face)
                        if (bmp != null) {
                            remoteThumbCache[face.id] = bmp
                            val selectedId = _uiState.value.selectedRemoteFace?.id
                            _uiState.value = _uiState.value.copy(
                                remoteThumbnails = remoteThumbCache.toMap(),
                                remotePreviewBitmap = if (selectedId == face.id) bmp else _uiState.value.remotePreviewBitmap,
                                estimatedBinKb = if (selectedId == face.id) face.sizeBytes / 1024 else _uiState.value.estimatedBinKb
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    remoteLoading = false,
                    remoteError = "Failed to load catalog: ${e.message ?: "Network error"}"
                )
            }
        }
    }

    fun selectRemoteFace(face: RemoteWatchFace) {
        val cached = remoteThumbCache[face.id]
        _uiState.value = _uiState.value.copy(
            selectedRemoteFace = face,
            remotePreviewBitmap = cached,
            estimatedBinKb = face.sizeBytes / 1024
        )
        if (cached == null) {
            viewModelScope.launch(Dispatchers.IO) {
                val bmp = loadOrFetchRemotePreview(face)
                if (bmp != null) {
                    remoteThumbCache[face.id] = bmp
                    if (_uiState.value.selectedRemoteFace?.id == face.id) {
                        _uiState.value = _uiState.value.copy(
                            remoteThumbnails = remoteThumbCache.toMap(),
                            remotePreviewBitmap = bmp
                        )
                    }
                }
            }
        }
    }

    fun uploadRemoteFace(face: RemoteWatchFace) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = _uiState.value.copy(isBuilding = true, saveStatus = "Downloading ${face.name}...")
            try {
                val cacheDir = File(context.cacheDir, "remote_dials").apply { mkdirs() }
                val cachedBin = File(cacheDir, "${face.id}.bin")
                val bin = if (cachedBin.exists() && cachedBin.length() == face.sizeBytes.toLong() && face.sizeBytes > 0) {
                    cachedBin.readBytes()
                } else {
                    val downloaded = fetchRemoteBytes(face.binUrl)
                    cachedBin.writeBytes(downloaded)
                    downloaded
                }
                _uiState.value = _uiState.value.copy(
                    isBuilding = false,
                    estimatedBinKb = bin.size / 1024,
                    saveStatus = null
                )
                // Store faces are NOT saved to Recent Watch Faces (only Photo/GIF faces are saved there).
                bleManager.uploadWatchFace(bin)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isBuilding = false,
                    saveStatus = "Download failed: ${e.message ?: "Network error"}"
                )
            }
        }
    }

    private fun loadOrFetchRemotePreview(face: RemoteWatchFace): Bitmap? {
        return try {
            val cacheDir = File(context.cacheDir, "remote_previews").apply { mkdirs() }
            val file = File(cacheDir, "${face.id}.png")
            val bytes = if (file.exists() && file.length() > 0L) {
                file.readBytes()
            } else {
                val downloaded = fetchRemoteBytes(face.previewUrl)
                file.writeBytes(downloaded)
                downloaded
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchRemoteBytes(urlStr: String): ByteArray {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}
