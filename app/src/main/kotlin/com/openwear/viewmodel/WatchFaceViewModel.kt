package com.openwear.viewmodel

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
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
import com.openwear.ble.PhotoEditorConfig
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
import javax.inject.Inject

data class WatchFaceUiState(
    val selectedStyle: WatchFaceStyle = WatchFaceStyle.METAL_157_CYAN,
    val selectedLayout: WatchFaceLayout = WatchFaceLayout.DIGITAL_DASHBOARD,
    val accentColor: Int = AndroidColor.parseColor("#00BFA5"),
    val photoConfig: PhotoEditorConfig = PhotoEditorConfig(),
    val gifDelayMs: Int = 150,
    val isMultiFramePhoto: Boolean = false,
    val previewFrames: List<Bitmap> = emptyList(),
    val isBuilding: Boolean = false,
    val saveStatus: String? = null
)

@HiltViewModel
class WatchFaceViewModel @Inject constructor(
    private val bleManager: BleManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(WatchFaceUiState())
    val uiState: StateFlow<WatchFaceUiState> = _uiState.asStateFlow()

    val uploadProgress: StateFlow<Float?> = bleManager.dialUploadProgress
    val uploadStatus: StateFlow<String?> = bleManager.dialUploadStatus

    private var customFrames: List<Bitmap> = emptyList()

    init {
        refreshPreview()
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
            val composited = if (rawFrames.isEmpty()) {
                emptyList()
            } else {
                rawFrames.map { frame ->
                    WatchFaceBuilder.renderPreviewComposite(
                        style = st.selectedStyle,
                        bgFrame = frame,
                        layout = st.selectedLayout,
                        accentColor = st.accentColor,
                        photoConfig = if (st.selectedStyle == WatchFaceStyle.PHOTO) st.photoConfig else null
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
            _uiState.value = _uiState.value.copy(isBuilding = false)
            bleManager.uploadWatchFace(bin)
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
}
