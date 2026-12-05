package com.openwear.ble

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class WatchFaceStyle(val label: String, val isAnimated: Boolean, val defaultLayout: WatchFaceLayout = WatchFaceLayout.DIGITAL_DASHBOARD) {
    METAL_157_CYAN("Metal 157 (Retro LCD)", false, WatchFaceLayout.DIGITAL_DASHBOARD),
    SUPER_TERMINAL("Super Terminal", false, WatchFaceLayout.DIGITAL_DASHBOARD),
    STEAMPUNK_BRASS("Steampunk Brass", false, WatchFaceLayout.DIGITAL_DASHBOARD),
    GANI_13("Gani 13 Tactical", false, WatchFaceLayout.DIGITAL_DASHBOARD),
    V2_AMBER("V2 Digital Amber", false, WatchFaceLayout.DIGITAL_DASHBOARD),
    STATIC_POWER("Static Power (Animated)", true, WatchFaceLayout.COMPACT_PHOTO),
    NEON_PULSE("Neon Pulse (Animated)", true, WatchFaceLayout.COMPACT_PHOTO),
    RADAR_SWEEP("Radar Sweep (Animated)", true, WatchFaceLayout.COMPACT_PHOTO),
    STARFIELD("Starfield (Animated)", true, WatchFaceLayout.COMPACT_PHOTO),
    OCEAN_WAVE("Ocean Wave (Animated)", true, WatchFaceLayout.COMPACT_PHOTO),
    PHOTO("Custom Photo / GIF", false, WatchFaceLayout.COMPACT_PHOTO)
}

enum class WatchFaceLayout(val label: String) {
    DIGITAL_DASHBOARD("Dashboard"),
    COMPACT_PHOTO("Top/Bottom"),
    LARGE_TIME("Large Time")
}

enum class PhotoFilterMode(val label: String) {
    ORIGINAL("Original"),
    BW("B&W"),
    HIGH_CONTRAST("Vivid"),
    WARM("Warm"),
    COOL("Cool")
}

enum class ClockPosition(val label: String) {
    TOP("Top"),
    CENTER("Center"),
    BOTTOM("Bottom")
}

enum class DigitFontStyle(val label: String) {
    BOLD("Bold"),
    MONO("Terminal"),
    SERIF("Classic"),
    SEVEN_SEG("7-Seg LCD")
}

data class PhotoEditorConfig(
    val panX: Float = 0f,       // -1f..1f
    val panY: Float = 0f,       // -1f..1f
    val zoom: Float = 1f,       // 1f..3f
    val rotationDeg: Int = 0,   // 0, 90, 180, 270
    val dimPercent: Int = 15,   // 0..70
    val vignette: Boolean = true,
    val filter: PhotoFilterMode = PhotoFilterMode.ORIGINAL,
    val clockPosition: ClockPosition = ClockPosition.TOP,
    val fontStyle: DigitFontStyle = DigitFontStyle.BOLD,
    val showDate: Boolean = true,
    val showSteps: Boolean = true,
    val showHeart: Boolean = false,
    val showBattery: Boolean = true,
    val showTicks: Boolean = false,
    val clockColor: Int = Color.WHITE,
    val use12Hour: Boolean = false,
    val compactClock: Boolean = false
)

data class PreviewTelemetry(
    val steps: Int = 2963,
    val heartRate: Int = 76,
    val battery: Int = 85
)

/**
 * Builds UTE / GloryFit watch-face `.bin` files for the DIZO Watch R Talk Go (360x360, screenType=2).
 */
object WatchFaceBuilder {

    const val SCREEN = 360
    const val SCREEN_TYPE = 0

    const val TYPE_HAND_HOUR = 1
    const val TYPE_HAND_MIN = 2
    const val TYPE_HAND_SEC = 3
    const val TYPE_HOUR_NUM = 4
    const val TYPE_MIN_NUM = 5
    const val TYPE_BACKGROUND = 10
    const val TYPE_MONTH_NUM = 11
    const val TYPE_DAY_NUM = 13
    const val TYPE_MONTH_DAY_SEP = 14
    const val TYPE_AOD = 17
    const val TYPE_HEART_ICON = 18
    const val TYPE_HEART_NUM = 19
    const val TYPE_STEP_ICON = 24
    const val TYPE_STEP_NUM = 25
    const val TYPE_BAT_NUM = 33
    const val TYPE_BAT_PERCENT = 34
    const val TYPE_HOUR_MIN_COLON = 49

    class Element(
        val type: Int,
        val width: Int,
        val height: Int,
        val x: Int,
        val y: Int,
        val data: ByteArray,
        val animCnt: Int = 1,
        val animTimeMs: Int = 0
    )

    fun packRgb565(argb: IntArray, width: Int, height: Int): ByteArray {
        val out = ByteArray(width * height * 2)
        var j = 0
        for (i in 0 until width * height) {
            val p = argb[i]
            val r = (p ushr 19) and 0x1F
            val g = (p ushr 10) and 0x3F
            val b = (p ushr 3) and 0x1F
            val v = (r shl 11) or (g shl 5) or b
            out[j++] = ((v ushr 8) and 0xFF).toByte()
            out[j++] = (v and 0xFF).toByte()
        }
        return out
    }

    private fun le2(n: Int): ByteArray =
        byteArrayOf((n and 0xFF).toByte(), ((n ushr 8) and 0xFF).toByte())

    private fun le4(n: Int): ByteArray = byteArrayOf(
        (n and 0xFF).toByte(), ((n ushr 8) and 0xFF).toByte(),
        ((n ushr 16) and 0xFF).toByte(), ((n ushr 24) and 0xFF).toByte()
    )

    fun rleCompressFrame(px: ByteArray, width: Int, height: Int): ByteArray {
        val b = ByteArray(8 + px.size)
        b[0] = 0x30; b[1] = 0x10
        b[2] = ((width ushr 8) and 0xFF).toByte(); b[3] = (width and 0xFF).toByte()
        b[4] = ((height ushr 8) and 0xFF).toByte(); b[5] = (height and 0xFF).toByte()
        b[6] = 1; b[7] = 0x1B
        System.arraycopy(px, 0, b, 8, px.size)

        var rowDataOffset = height * 4
        val rowTable = ByteArrayOutputStream()
        val comp = ByteArrayOutputStream()

        for (row in 0 until height) {
            val rowStart = row * width * 2 + 8
            var runLen = 0
            var prevRunLen = 0
            var col = 0
            var runAnchor = 0
            var rowBytes = 0
            var prevToken = ByteArray(0)

            while (col < width) {
                val anchorIdx = rowStart + runAnchor * 2
                val curIdx = rowStart + col * 2
                if (b[anchorIdx] == b[curIdx] && b[anchorIdx + 1] == b[curIdx + 1] && runLen != 255) {
                    runLen++
                    col++
                    if (col < width) continue
                }
                val tok: ByteArray
                if (prevRunLen == 0) {
                    tok = byteArrayOf(1, runLen.toByte(), b[anchorIdx], b[anchorIdx + 1])
                } else if (prevRunLen == runLen && (prevToken[0].toInt() and 0xFF) < 255) {
                    tok = ByteArray(prevToken.size + 2)
                    System.arraycopy(prevToken, 0, tok, 0, prevToken.size)
                    tok[0] = ((prevToken[0].toInt() and 0xFF) + 1).toByte()
                    tok[prevToken.size] = b[anchorIdx]
                    tok[prevToken.size + 1] = b[anchorIdx + 1]
                } else {
                    comp.write(prevToken)
                    rowBytes += prevToken.size
                    tok = byteArrayOf(1, runLen.toByte(), b[anchorIdx], b[anchorIdx + 1])
                }
                if (col == width) {
                    comp.write(tok)
                    rowTable.write(le4(rowDataOffset))
                    rowBytes += tok.size
                    rowDataOffset += rowBytes
                    break
                }
                prevRunLen = runLen
                prevToken = tok
                runAnchor = col
                runLen = 0
            }
        }
        val body = rowTable.toByteArray() + comp.toByteArray()
        return le4(body.size) + body
    }

    fun assemble(width: Int, height: Int, elements: List<Element>): ByteArray {
        val sorted = elements.sortedBy { it.type }
        var offset = (sorted.size + 1) * 24 + 2
        val seen = HashMap<Int, Int>()
        val blobs = ArrayList<ByteArray>()
        val starts = IntArray(sorted.size)

        sorted.forEachIndexed { i, e ->
            val hash = e.data.contentHashCode()
            val shared = seen[hash]
            if (shared != null && blobs.any { it.contentEquals(e.data) }) {
                starts[i] = shared
            } else {
                starts[i] = offset
                seen[hash] = offset
                blobs.add(e.data)
                offset += e.data.size
            }
        }

        val dir = ByteArrayOutputStream()
        sorted.forEachIndexed { i, e ->
            dir.write(le2(e.type))
            dir.write(le2(e.width))
            dir.write(le4(starts[i]))
            dir.write(le2(e.height))
            dir.write(le2(e.x))
            dir.write(le2(e.y))
            dir.write(le2(e.animTimeMs))
            dir.write(e.animCnt and 0xFF)
            dir.write(ByteArray(7))
        }
        dir.write(byteArrayOf(0, 0))

        val payload = ByteArrayOutputStream()
        payload.write(dir.toByteArray())
        blobs.forEach { payload.write(it) }
        val payloadBytes = payload.toByteArray()
        val crc = CRC32().apply { update(payloadBytes) }.value

        val hasBg = if (sorted.any { it.type == TYPE_BACKGROUND }) 1 else 0
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x71, 0xDE.toByte(), 0x41, 0x01))
        out.write(le4(payloadBytes.size))
        out.write(le4(crc.toInt()))
        out.write(le2(width))
        out.write(le2(height))
        out.write(SCREEN_TYPE)
        out.write(hasBg)
        out.write(0xFF)
        out.write(byteArrayOf(0x02, 0x0E, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
        out.write(payloadBytes)
        return out.toByteArray()
    }

    fun buildPhotoDial(
        bgBitmap: Bitmap,
        accentColor: Int = Color.WHITE,
        layout: WatchFaceLayout = WatchFaceLayout.COMPACT_PHOTO,
        style: WatchFaceStyle = WatchFaceStyle.PHOTO,
        photoConfig: PhotoEditorConfig? = null
    ): ByteArray {
        val scaled = if (style == WatchFaceStyle.PHOTO && photoConfig != null) {
            applyPhotoAdjustments(bgBitmap, photoConfig, accentColor)
        } else {
            centerCrop360(bgBitmap)
        }
        val argb = IntArray(SCREEN * SCREEN)
        scaled.getPixels(argb, 0, SCREEN, 0, 0, SCREEN, SCREEN)
        val rle = rleCompressFrame(packRgb565(argb, SCREEN, SCREEN), SCREEN, SCREEN)
        val elems = mutableListOf(
            Element(TYPE_BACKGROUND, SCREEN, SCREEN, 0, 0, rle),
            Element(TYPE_AOD, SCREEN, SCREEN, 0, 0, rle)
        )
        elems.addAll(buildOverlayElements(layout, accentColor, style, photoConfig))
        return assemble(SCREEN, SCREEN, elems)
    }

    fun buildAnimatedDial(
        frames: List<Bitmap>,
        frameDelayMs: Int = 150,
        accentColor: Int = Color.WHITE,
        layout: WatchFaceLayout = WatchFaceLayout.COMPACT_PHOTO,
        style: WatchFaceStyle = WatchFaceStyle.NEON_PULSE,
        photoConfig: PhotoEditorConfig? = null
    ): ByteArray {
        val safeFrames = frames.take(10).ifEmpty { listOf(renderPresetFrame(WatchFaceStyle.NEON_PULSE, 0, accentColor)) }
        val overlays = buildOverlayElements(layout, accentColor, style, photoConfig)
        val overheadBytes = 320 + overlays.sumOf { it.data.size }
        val maxTotalBytes = 900_000 // Safe margin under watch 1,048,576 B (0x00100000) dial limit

        val blob = ByteArrayOutputStream()
        var firstRle = ByteArray(0)
        var keptFrames = 0
        for (idx in safeFrames.indices) {
            val scaled = if (style == WatchFaceStyle.PHOTO && photoConfig != null) {
                applyPhotoAdjustments(safeFrames[idx], photoConfig, accentColor)
            } else {
                centerCrop360(safeFrames[idx])
            }
            val argb = IntArray(SCREEN * SCREEN)
            scaled.getPixels(argb, 0, SCREEN, 0, 0, SCREEN, SCREEN)
            val rle = rleCompressFrame(packRgb565(argb, SCREEN, SCREEN), SCREEN, SCREEN)
            if (idx == 0) {
                firstRle = rle
                blob.write(rle)
                keptFrames = 1
            } else {
                val projected = overheadBytes + firstRle.size + blob.size() + rle.size
                if (projected > maxTotalBytes) break
                blob.write(rle)
                keptFrames++
            }
        }
        val animBytes = blob.toByteArray()
        val elems = mutableListOf(
            Element(TYPE_BACKGROUND, SCREEN, SCREEN, 0, 0, firstRle, animCnt = 1, animTimeMs = 0),
            Element(TYPE_AOD, SCREEN, SCREEN, 0, 0, animBytes, animCnt = keptFrames, animTimeMs = frameDelayMs)
        )
        elems.addAll(overlays)
        return assemble(SCREEN, SCREEN, elems)
    }

    fun generateAnimatedPresetFrames(style: WatchFaceStyle, accentColor: Int, frameCount: Int = 8): List<Bitmap> {
        return (0 until frameCount).map { i -> renderPresetFrame(style, i, accentColor, frameCount) }
    }

    fun renderPresetFrame(style: WatchFaceStyle, frameIdx: Int, accentColor: Int, totalFrames: Int = 8): Bitmap {
        val bmp = Bitmap.createBitmap(SCREEN, SCREEN, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.BLACK)
        val t = frameIdx.toFloat() / totalFrames.coerceAtLeast(1)
        val cx = SCREEN / 2f
        val cy = SCREEN / 2f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style) {
            WatchFaceStyle.NEON_PULSE -> {
                val pulse = 0.5f + 0.5f * sin(t * 2f * PI.toFloat())
                paint.style = Paint.Style.STROKE
                for (ring in 1..4) {
                    paint.color = accentColor
                    paint.alpha = (40 + 160 * pulse / ring).toInt().coerceIn(20, 255)
                    paint.strokeWidth = 6f + pulse * 6f
                    canvas.drawCircle(cx, cy, 45f * ring + pulse * 14f, paint)
                }
            }
            WatchFaceStyle.RADAR_SWEEP -> {
                paint.style = Paint.Style.STROKE
                paint.color = accentColor
                paint.alpha = 70
                paint.strokeWidth = 2f
                listOf(60f, 110f, 160f).forEach { r -> canvas.drawCircle(cx, cy, r, paint) }
                paint.style = Paint.Style.FILL
                paint.alpha = 140
                val angle = t * 360f
                canvas.drawArc(RectF(16f, 16f, SCREEN - 16f, SCREEN - 16f), angle, 45f, true, paint)
            }
            WatchFaceStyle.STARFIELD -> {
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                for (s in 0 until 45) {
                    val baseAngle = (s * 137.5f) * PI.toFloat() / 180f
                    val dist = ((s * 29 + frameIdx * 22) % 175).toFloat()
                    val r = 1.5f + (dist / 175f) * 3.5f
                    paint.alpha = (80 + (dist / 175f) * 175).toInt().coerceIn(50, 255)
                    canvas.drawCircle(cx + cos(baseAngle) * dist, cy + sin(baseAngle) * dist, r, paint)
                }
            }
            WatchFaceStyle.OCEAN_WAVE -> {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                for (w in 0..4) {
                    paint.color = accentColor
                    paint.alpha = 90 + w * 30
                    val yBase = 110f + w * 42f
                    var prevX = 0f
                    var prevY = yBase
                    for (x in 12..SCREEN step 12) {
                        val y = yBase + sin((x / 50f) + t * 2f * PI.toFloat() + w) * 16f
                        canvas.drawLine(prevX, prevY, x.toFloat(), y, paint)
                        prevX = x.toFloat()
                        prevY = y
                    }
                }
            }
            WatchFaceStyle.METAL_157_CYAN -> {
                // Brushed dark gunmetal + hex mesh + cyan LCD windows + bottom fuel gauge
                canvas.drawColor(Color.rgb(8, 12, 16))
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(22, 30, 38)
                for (y in 18 until SCREEN - 18 step 10) {
                    val shift = if ((y / 10) % 2 == 0) 0 else 5
                    for (x in 18 until SCREEN - 18 step 10) {
                        canvas.drawCircle((x + shift).toFloat(), y.toFloat(), 2.2f, paint)
                    }
                }
                // Metallic outer bezel
                paint.style = Paint.Style.STROKE
                paint.shader = LinearGradient(0f, 0f, SCREEN.toFloat(), SCREEN.toFloat(), Color.rgb(160, 175, 190), Color.rgb(45, 55, 65), Shader.TileMode.CLAMP)
                paint.strokeWidth = 10f
                canvas.drawCircle(cx, cy, 173f, paint)
                paint.shader = null
                val cyan = Color.parseColor("#00B8FF")
                // Top left DATE box & top right STEP box
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(40, 0, 184, 255)
                canvas.drawRoundRect(RectF(62f, 54f, 162f, 108f), 10f, 10f, paint)
                canvas.drawRoundRect(RectF(198f, 54f, 298f, 108f), 10f, 10f, paint)
                // Center giant LCD frame
                canvas.drawRoundRect(RectF(36f, 120f, SCREEN - 36f, 224f), 14f, 14f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = cyan
                paint.strokeWidth = 2f
                canvas.drawRoundRect(RectF(62f, 54f, 162f, 108f), 10f, 10f, paint)
                canvas.drawRoundRect(RectF(198f, 54f, 298f, 108f), 10f, 10f, paint)
                canvas.drawRoundRect(RectF(36f, 120f, SCREEN - 36f, 224f), 14f, 14f, paint)
                // Bottom fuel-gauge battery bar
                canvas.drawLine(76f, 252f, SCREEN - 76f, 252f, paint)
                paint.color = Color.parseColor("#FF4444")
                canvas.drawRect(cx - 2f, 240f, cx + 2f, 256f, paint)
                paint.style = Paint.Style.FILL
                paint.color = cyan
                paint.textSize = 11f
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                canvas.drawText("DATE", 112f, 68f, paint)
                canvas.drawText("STEPS", 248f, 68f, paint)
                canvas.drawText("100   50   00", cx, 270f, paint)
                canvas.drawText("POWER %", cx, 326f, paint)
            }
            WatchFaceStyle.SUPER_TERMINAL -> {
                canvas.drawColor(Color.BLACK)
                val green = Color.parseColor("#39FF14")
                paint.style = Paint.Style.STROKE
                paint.color = Color.argb(120, 57, 255, 20)
                paint.strokeWidth = 1.5f
                canvas.drawCircle(cx, cy, 174f, paint)
                canvas.drawLine(36f, 118f, SCREEN - 36f, 118f, paint)
                canvas.drawLine(36f, 198f, SCREEN - 36f, 198f, paint)
                canvas.drawLine(36f, 268f, SCREEN - 36f, 268f, paint)
                paint.style = Paint.Style.FILL
                paint.color = green
                paint.typeface = Typeface.MONOSPACE
                paint.textSize = 12f
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText(">_ D WEAR OS v2", 62f, 140f, paint)
                canvas.drawText("DATE:", 62f, 168f, paint)
                canvas.drawText("STEPS TAKEN:", 54f, 222f, paint)
                canvas.drawText("PULSE RATE:", 54f, 248f, paint)
                canvas.drawText("HOST BAT:", 98f, 294f, paint)
            }
            WatchFaceStyle.STEAMPUNK_BRASS -> {
                // Dark bronze radial + layered mechanical gears + central riveted brass LCD window
                paint.shader = RadialGradient(cx, cy, 180f, Color.rgb(68, 48, 22), Color.rgb(16, 12, 6), Shader.TileMode.CLAMP)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, 178f, paint)
                paint.shader = null
                val brass = Color.parseColor("#D4AF37")
                val bronze = Color.parseColor("#8C6928")
                drawGear(canvas, 84f, 96f, 44f, 10, bronze)
                drawGear(canvas, 276f, 96f, 40f, 9, brass)
                drawGear(canvas, 96f, 268f, 48f, 12, brass)
                drawGear(canvas, 264f, 268f, 42f, 10, bronze)
                // Metallic brass bezel
                paint.style = Paint.Style.STROKE
                paint.shader = LinearGradient(0f, 0f, SCREEN.toFloat(), SCREEN.toFloat(), Color.parseColor("#F5D77F"), Color.parseColor("#7A591C"), Shader.TileMode.CLAMP)
                paint.strokeWidth = 10f
                canvas.drawCircle(cx, cy, 172f, paint)
                paint.shader = null
                // Central riveted dark panel
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(22, 18, 12)
                canvas.drawRoundRect(RectF(42f, 92f, SCREEN - 42f, 268f), 20f, 20f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = brass
                paint.strokeWidth = 4f
                canvas.drawRoundRect(RectF(42f, 92f, SCREEN - 42f, 268f), 20f, 20f, paint)
                // LED battery meter bars at top of window
                paint.style = Paint.Style.FILL
                val ledColors = listOf("#00E676", "#00E676", "#00E676", "#FFD54F", "#FF5252", "#FF5252", "#FFD54F", "#00E676", "#00E676", "#00E676")
                ledColors.forEachIndexed { idx, hex ->
                    paint.color = Color.parseColor(hex)
                    canvas.drawRoundRect(RectF(72f + idx * 22f, 110f, 88f + idx * 22f, 134f), 3f, 3f, paint)
                }
            }
            WatchFaceStyle.GANI_13 -> {
                // Dark tactical world-map HUD
                canvas.drawColor(Color.rgb(12, 16, 22))
                paint.style = Paint.Style.STROKE
                paint.shader = LinearGradient(0f, 0f, SCREEN.toFloat(), SCREEN.toFloat(), Color.rgb(120, 130, 145), Color.rgb(40, 48, 56), Shader.TileMode.CLAMP)
                paint.strokeWidth = 8f
                canvas.drawCircle(cx, cy, 174f, paint)
                paint.shader = null
                // Pixel world map dots in blue/gold
                paint.style = Paint.Style.FILL
                for (row in 0..8) {
                    for (col in 0..16) {
                        val px = 64f + col * 14f
                        val py = 152f + row * 9f
                        if (((row * 7 + col * 13) % 5) < 3 && (col !in 7..8 || row < 5)) {
                            paint.color = if (col > 10) Color.argb(110, 255, 200, 60) else Color.argb(120, 30, 144, 255)
                            canvas.drawRect(px, py, px + 8f, py + 5f, paint)
                        }
                    }
                }
                // Tactical HUD boxes
                paint.color = Color.argb(200, 26, 32, 42)
                canvas.drawRoundRect(RectF(56f, 64f, 162f, 126f), 8f, 8f, paint)
                canvas.drawRoundRect(RectF(176f, 64f, 304f, 126f), 8f, 8f, paint)
                paint.style = Paint.Style.STROKE
                paint.color = Color.rgb(80, 110, 145)
                paint.strokeWidth = 1.5f
                canvas.drawRoundRect(RectF(56f, 64f, 162f, 126f), 8f, 8f, paint)
                canvas.drawRoundRect(RectF(176f, 64f, 304f, 126f), 8f, 8f, paint)
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(150, 185, 220)
                paint.textSize = 11f
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText("DATE", 66f, 80f, paint)
                canvas.drawText("CHRONO", 186f, 80f, paint)
                canvas.drawText("STEPS", 66f, 246f, paint)
                canvas.drawText("PULSE", 214f, 246f, paint)
            }
            WatchFaceStyle.V2_AMBER -> {
                paint.shader = RadialGradient(cx, cy, 175f, Color.rgb(46, 32, 16), Color.rgb(8, 6, 4), Shader.TileMode.CLAMP)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(cx, cy, 178f, paint)
                paint.shader = null
                val amber = Color.parseColor("#E6C280")
                paint.style = Paint.Style.STROKE
                paint.color = Color.argb(110, 230, 194, 128)
                paint.strokeWidth = 2f
                canvas.drawCircle(cx, cy, 168f, paint)
                paint.style = Paint.Style.FILL
                paint.color = amber
                paint.textSize = 13f
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                canvas.drawText("V2 DIGITAL // FIELD", cx, 88f, paint)
            }
            WatchFaceStyle.STATIC_POWER -> {
                val pulse = 0.5f + 0.5f * sin(t * 2f * PI.toFloat())
                paint.style = Paint.Style.STROKE
                paint.color = Color.parseColor("#AA00FF")
                paint.strokeWidth = 6f
                canvas.drawCircle(cx, cy, 166f, paint)
                paint.color = Color.parseColor("#00E5FF")
                paint.strokeWidth = 4f
                canvas.drawArc(RectF(26f, 26f, SCREEN - 26f, SCREEN - 26f), t * 360f, 120f, false, paint)
                paint.style = Paint.Style.FILL
                paint.alpha = (110 + 130 * pulse).toInt().coerceIn(40, 255)
                canvas.drawCircle(cx, cy, 34f + pulse * 18f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(cx, cy, 12f + pulse * 6f, paint)
            }
            WatchFaceStyle.PHOTO -> Unit
        }
        return bmp
    }

    private fun drawDialTicks(bmp: Bitmap, accentColor: Int) {
        val canvas = Canvas(bmp)
        val cx = SCREEN / 2f
        val cy = SCREEN / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 200
            strokeCap = Paint.Cap.ROUND
        }
        for (i in 0 until 12) {
            val a = (i * 30.0) * PI / 180.0
            val rIn = if (i % 3 == 0) 150f else 160f
            val rOut = 172f
            paint.strokeWidth = if (i % 3 == 0) 4f else 2f
            canvas.drawLine(
                cx + (cos(a) * rIn).toFloat(),
                cy + (sin(a) * rIn).toFloat(),
                cx + (cos(a) * rOut).toFloat(),
                cy + (sin(a) * rOut).toFloat(),
                paint
            )
        }
    }

    private fun drawGear(canvas: Canvas, cx: Float, cy: Float, radius: Float, teeth: Int, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
            alpha = 180
        }
        canvas.drawCircle(cx, cy, radius * 0.78f, paint)
        for (i in 0 until teeth) {
            val a = (i * 360.0 / teeth) * PI / 180.0
            val tx = cx + (cos(a) * radius * 0.88f).toFloat()
            val ty = cy + (sin(a) * radius * 0.88f).toFloat()
            canvas.drawCircle(tx, ty, radius * 0.16f, paint)
        }
        paint.color = Color.rgb(24, 18, 10)
        canvas.drawCircle(cx, cy, radius * 0.34f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = color
        paint.strokeWidth = 3f
        canvas.drawCircle(cx, cy, radius * 0.56f, paint)
    }

    fun applyPhotoAdjustments(src: Bitmap, cfg: PhotoEditorConfig, accentColor: Int): Bitmap {
        val out = Bitmap.createBitmap(SCREEN, SCREEN, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.BLACK)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        when (cfg.filter) {
            PhotoFilterMode.ORIGINAL -> Unit
            PhotoFilterMode.BW -> paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            PhotoFilterMode.HIGH_CONTRAST -> {
                val c = 1.35f
                val t = (-0.5f * c + 0.5f) * 255f
                paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            PhotoFilterMode.WARM -> paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                1.15f, 0f, 0f, 0f, 10f,
                0f, 1.02f, 0f, 0f, 0f,
                0f, 0f, 0.85f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )))
            PhotoFilterMode.COOL -> paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                0.88f, 0f, 0f, 0f, 0f,
                0f, 1.02f, 0f, 0f, 0f,
                0f, 0f, 1.18f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )))
        }

        val scaleBase = maxOf(SCREEN.toFloat() / src.width, SCREEN.toFloat() / src.height) * cfg.zoom.coerceIn(1f, 3f)
        val m = Matrix()
        m.postTranslate(-src.width / 2f, -src.height / 2f)
        m.postRotate(cfg.rotationDeg.toFloat())
        m.postScale(scaleBase, scaleBase)
        m.postTranslate(SCREEN / 2f + cfg.panX * 140f, SCREEN / 2f + cfg.panY * 140f)
        canvas.drawBitmap(src, m, paint)

        if (cfg.dimPercent > 0) {
            val alpha = (cfg.dimPercent.coerceIn(0, 75) * 255) / 100
            canvas.drawColor(Color.argb(alpha, 0, 0, 0))
        }
        if (cfg.vignette) {
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    SCREEN / 2f, SCREEN / 2f, SCREEN * 0.56f,
                    intArrayOf(Color.TRANSPARENT, Color.argb(145, 0, 0, 0)),
                    floatArrayOf(0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(SCREEN / 2f, SCREEN / 2f, SCREEN / 2f, vPaint)
        }
        if (cfg.showTicks) {
            drawDialTicks(out, accentColor)
        }
        return out
    }

    fun renderPreviewComposite(
        style: WatchFaceStyle,
        bgFrame: Bitmap?,
        layout: WatchFaceLayout,
        accentColor: Int,
        photoConfig: PhotoEditorConfig? = null,
        telemetry: PreviewTelemetry = PreviewTelemetry()
    ): Bitmap {
        val base = when {
            style == WatchFaceStyle.PHOTO && bgFrame != null && photoConfig != null ->
                applyPhotoAdjustments(bgFrame, photoConfig, accentColor)
            bgFrame != null -> centerCrop360(bgFrame)
            else -> renderPresetFrame(style, 0, accentColor, 1)
        }
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val specs = buildOverlaySpecs(layout, accentColor, style, photoConfig)
        val cal = java.util.Calendar.getInstance()
        val rawHour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val dispHour = if (photoConfig?.use12Hour == true) {
            val h12 = rawHour % 12
            if (h12 == 0) 12 else h12
        } else rawHour
        val hourStr = "%02d".format(dispHour)
        val minStr = "%02d".format(cal.get(java.util.Calendar.MINUTE))
        val monthStr = "%02d".format(cal.get(java.util.Calendar.MONTH) + 1)
        val dayStr = "%02d".format(cal.get(java.util.Calendar.DAY_OF_MONTH))
        val stepsStr = telemetry.steps.coerceIn(0, 99999).toString()
        val hrStr = telemetry.heartRate.coerceIn(0, 220).toString()
        val batStr = telemetry.battery.coerceIn(0, 100).toString().padStart(2, '0')
        for (s in specs) {
            when (s.type) {
                TYPE_HOUR_NUM -> {
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, hourStr[0].toString(), s.color, s.tf, s.sevenSeg), s.x.toFloat(), s.y.toFloat(), null)
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, hourStr[1].toString(), s.color, s.tf, s.sevenSeg), (s.x + s.w).toFloat(), s.y.toFloat(), null)
                }
                TYPE_HOUR_MIN_COLON -> canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, ":", s.color, s.tf, s.sevenSeg), s.x.toFloat(), s.y.toFloat(), null)
                TYPE_MIN_NUM -> {
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, minStr[0].toString(), s.color, s.tf, s.sevenSeg), s.x.toFloat(), s.y.toFloat(), null)
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, minStr[1].toString(), s.color, s.tf, s.sevenSeg), (s.x + s.w).toFloat(), s.y.toFloat(), null)
                }
                TYPE_MONTH_NUM -> {
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, monthStr[0].toString(), s.color, s.tf, s.sevenSeg), s.x.toFloat(), s.y.toFloat(), null)
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, monthStr[1].toString(), s.color, s.tf, s.sevenSeg), (s.x + s.w).toFloat(), s.y.toFloat(), null)
                }
                TYPE_MONTH_DAY_SEP -> canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, "/", s.color, s.tf, s.sevenSeg), s.x.toFloat(), s.y.toFloat(), null)
                TYPE_DAY_NUM -> {
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, dayStr[0].toString(), s.color, s.tf, s.sevenSeg), s.x.toFloat(), s.y.toFloat(), null)
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, dayStr[1].toString(), s.color, s.tf, s.sevenSeg), (s.x + s.w).toFloat(), s.y.toFloat(), null)
                }
                TYPE_STEP_ICON -> canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, "S", s.color, s.tf, false), s.x.toFloat(), s.y.toFloat(), null)
                TYPE_STEP_NUM -> stepsStr.forEachIndexed { idx, ch ->
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, ch.toString(), s.color, s.tf, s.sevenSeg), (s.x + idx * s.w).toFloat(), s.y.toFloat(), null)
                }
                TYPE_HEART_ICON -> canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, "♥", s.color, s.tf, false), s.x.toFloat(), s.y.toFloat(), null)
                TYPE_HEART_NUM -> hrStr.forEachIndexed { idx, ch ->
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, ch.toString(), s.color, s.tf, s.sevenSeg), (s.x + idx * s.w).toFloat(), s.y.toFloat(), null)
                }
                TYPE_BAT_NUM -> batStr.forEachIndexed { idx, ch ->
                    canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, ch.toString(), s.color, s.tf, s.sevenSeg), (s.x + idx * s.w).toFloat(), s.y.toFloat(), null)
                }
                TYPE_BAT_PERCENT -> canvas.drawBitmap(renderGlyphBitmap(s.w, s.h, "%", s.color, s.tf, false), s.x.toFloat(), s.y.toFloat(), null)
            }
        }
        return out
    }

    private data class OverlaySpec(
        val type: Int,
        val w: Int,
        val h: Int,
        val x: Int,
        val y: Int,
        val color: Int,
        val tf: Typeface,
        val sevenSeg: Boolean
    )

    private fun buildOverlaySpecs(
        layout: WatchFaceLayout,
        accentColor: Int,
        style: WatchFaceStyle,
        photoConfig: PhotoEditorConfig?
    ): List<OverlaySpec> {
        val out = mutableListOf<OverlaySpec>()
        fun addClock(x: Int, y: Int, dw: Int, dh: Int, color: Int, tf: Typeface, seg: Boolean) {
            val cw = (dw * 0.45f).toInt().coerceAtLeast(10)
            out.add(OverlaySpec(TYPE_HOUR_NUM, dw, dh, x, y, color, tf, seg))
            out.add(OverlaySpec(TYPE_HOUR_MIN_COLON, cw, dh, x + dw * 2, y, color, tf, seg))
            out.add(OverlaySpec(TYPE_MIN_NUM, dw, dh, x + dw * 2 + cw, y, color, tf, seg))
        }
        fun addDate(x: Int, y: Int, dw: Int, dh: Int, color: Int, tf: Typeface, seg: Boolean) {
            val sw = (dw * 0.65f).toInt().coerceAtLeast(10)
            out.add(OverlaySpec(TYPE_MONTH_NUM, dw, dh, x, y, color, tf, seg))
            out.add(OverlaySpec(TYPE_MONTH_DAY_SEP, sw, dh, x + dw * 2, y, color, tf, seg))
            out.add(OverlaySpec(TYPE_DAY_NUM, dw, dh, x + dw * 2 + sw, y, color, tf, seg))
        }
        fun addSteps(x: Int, y: Int, dw: Int, dh: Int, color: Int, tf: Typeface, seg: Boolean) {
            out.add(OverlaySpec(TYPE_STEP_ICON, dh, dh, x, y, color, tf, false))
            out.add(OverlaySpec(TYPE_STEP_NUM, dw, dh, x + dh + 2, y, color, tf, seg))
        }
        fun addHeart(x: Int, y: Int, dw: Int, dh: Int, color: Int, tf: Typeface, seg: Boolean) {
            out.add(OverlaySpec(TYPE_HEART_ICON, dh, dh, x, y, color, tf, false))
            out.add(OverlaySpec(TYPE_HEART_NUM, dw, dh, x + dh + 2, y, color, tf, seg))
        }
        fun addBat(x: Int, y: Int, dw: Int, dh: Int, color: Int, tf: Typeface, seg: Boolean) {
            out.add(OverlaySpec(TYPE_BAT_NUM, dw, dh, x, y, color, tf, seg))
            out.add(OverlaySpec(TYPE_BAT_PERCENT, dw, dh, x + dw * 2, y, color, tf, false))
        }

        if (style == WatchFaceStyle.PHOTO && photoConfig != null) {
            val tf = when (photoConfig.fontStyle) {
                DigitFontStyle.BOLD -> Typeface.DEFAULT_BOLD
                DigitFontStyle.MONO -> Typeface.MONOSPACE
                DigitFontStyle.SERIF -> Typeface.SERIF
                DigitFontStyle.SEVEN_SEG -> Typeface.DEFAULT_BOLD
            }
            val seg = photoConfig.fontStyle == DigitFontStyle.SEVEN_SEG
            val clockY = when {
                photoConfig.compactClock -> 312
                photoConfig.clockPosition == ClockPosition.TOP -> 40
                photoConfig.clockPosition == ClockPosition.CENTER -> 136
                else -> 228
            }
            val dw = when {
                photoConfig.compactClock -> 18
                photoConfig.clockPosition == ClockPosition.CENTER -> 44
                else -> 32
            }
            val dh = when {
                photoConfig.compactClock -> 28
                photoConfig.clockPosition == ClockPosition.CENTER -> 70
                else -> 50
            }
            val cw = (dw * 0.45f).toInt().coerceAtLeast(8)
            val clockX = (SCREEN - (dw * 4 + cw)) / 2
            addClock(clockX, clockY, dw, dh, photoConfig.clockColor, tf, seg)

            val infoY = if (photoConfig.clockPosition == ClockPosition.BOTTOM) 62 else 284
            if (photoConfig.showDate) addDate(86, infoY, 15, 22, accentColor, tf, seg)
            if (photoConfig.showBattery) addBat(214, infoY, 15, 22, accentColor, tf, seg)
            if (photoConfig.showSteps) addSteps(72, if (photoConfig.clockPosition == ClockPosition.TOP) 248 else 24, 14, 20, accentColor, tf, seg)
            if (photoConfig.showHeart) addHeart(210, if (photoConfig.clockPosition == ClockPosition.TOP) 248 else 24, 14, 20, Color.parseColor("#FF6E6E"), tf, seg)
            return out
        }

        // Store preset exact placements
        when (style) {
            WatchFaceStyle.METAL_157_CYAN -> {
                val cyan = Color.parseColor("#00D4FF")
                addDate(74, 74, 16, 24, cyan, Typeface.DEFAULT_BOLD, true)
                addSteps(206, 74, 15, 24, cyan, Typeface.DEFAULT_BOLD, true)
                addClock(64, 134, 48, 76, cyan, Typeface.DEFAULT_BOLD, true)
                addBat(156, 286, 16, 24, Color.WHITE, Typeface.DEFAULT_BOLD, true)
                return out
            }
            WatchFaceStyle.SUPER_TERMINAL -> {
                val green = Color.parseColor("#39FF14")
                addClock(112, 48, 30, 48, green, Typeface.MONOSPACE, false)
                addDate(114, 150, 15, 22, green, Typeface.MONOSPACE, false)
                addSteps(176, 204, 15, 22, green, Typeface.MONOSPACE, false)
                addHeart(176, 232, 15, 22, green, Typeface.MONOSPACE, false)
                addBat(184, 278, 15, 22, green, Typeface.MONOSPACE, false)
                return out
            }
            WatchFaceStyle.STEAMPUNK_BRASS -> {
                val gold = Color.parseColor("#F5D77F")
                addClock(78, 146, 42, 66, gold, Typeface.SERIF, false)
                addDate(76, 226, 15, 22, Color.WHITE, Typeface.SERIF, false)
                addBat(214, 226, 15, 22, gold, Typeface.SERIF, false)
                return out
            }
            WatchFaceStyle.GANI_13 -> {
                addDate(66, 88, 15, 24, Color.WHITE, Typeface.DEFAULT_BOLD, false)
                addClock(186, 86, 24, 38, Color.WHITE, Typeface.DEFAULT_BOLD, false)
                addSteps(64, 254, 15, 22, Color.parseColor("#00D4FF"), Typeface.DEFAULT_BOLD, false)
                addHeart(210, 254, 15, 22, Color.parseColor("#FF6E6E"), Typeface.DEFAULT_BOLD, false)
                addBat(154, 292, 15, 22, Color.WHITE, Typeface.DEFAULT_BOLD, false)
                return out
            }
            WatchFaceStyle.V2_AMBER -> {
                val amber = Color.parseColor("#E6C280")
                addClock(64, 114, 48, 76, amber, Typeface.SERIF, false)
                addDate(118, 208, 18, 26, Color.WHITE, Typeface.SERIF, false)
                addBat(146, 252, 16, 24, amber, Typeface.SERIF, false)
                return out
            }
            else -> Unit
        }

        // Generic animated presets
        when (layout) {
            WatchFaceLayout.DIGITAL_DASHBOARD -> {
                addClock(68, 102, 46, 74, Color.WHITE, Typeface.DEFAULT_BOLD, false)
                addDate(118, 190, 18, 26, accentColor, Typeface.DEFAULT_BOLD, false)
                addSteps(68, 234, 16, 24, Color.WHITE, Typeface.DEFAULT_BOLD, false)
                addHeart(202, 234, 16, 24, Color.parseColor("#FF6E6E"), Typeface.DEFAULT_BOLD, false)
                addBat(142, 284, 16, 22, accentColor, Typeface.DEFAULT_BOLD, false)
            }
            WatchFaceLayout.COMPACT_PHOTO -> {
                addClock(110, 36, 28, 44, Color.WHITE, Typeface.DEFAULT_BOLD, false)
                addDate(92, 290, 15, 22, accentColor, Typeface.DEFAULT_BOLD, false)
                addBat(200, 290, 15, 22, Color.WHITE, Typeface.DEFAULT_BOLD, false)
            }
            WatchFaceLayout.LARGE_TIME -> {
                addClock(56, 126, 52, 84, Color.WHITE, Typeface.DEFAULT_BOLD, false)
                addDate(116, 228, 18, 28, accentColor, Typeface.DEFAULT_BOLD, false)
            }
        }
        return out
    }

    private fun buildOverlayElements(
        layout: WatchFaceLayout,
        accentColor: Int,
        style: WatchFaceStyle,
        photoConfig: PhotoEditorConfig? = null
    ): List<Element> {
        val specs = buildOverlaySpecs(layout, accentColor, style, photoConfig)
        val stripCache = HashMap<String, ByteArray>()
        return specs.map { s ->
            when (s.type) {
                TYPE_HOUR_NUM, TYPE_MIN_NUM, TYPE_MONTH_NUM, TYPE_DAY_NUM,
                TYPE_STEP_NUM, TYPE_HEART_NUM, TYPE_BAT_NUM -> {
                    val key = "${s.w}x${s.h}:${s.color}:${s.tf.style}:${s.sevenSeg}"
                    val strip = stripCache.getOrPut(key) { buildGlyphStrip(s.w, s.h, s.color, s.tf, s.sevenSeg) }
                    Element(s.type, s.w, s.h, s.x, s.y, strip, animCnt = 14)
                }
                TYPE_HOUR_MIN_COLON -> Element(s.type, s.w, s.h, s.x, s.y, buildStaticGlyph(s.w, s.h, ":", s.color, s.tf, s.sevenSeg), animCnt = 1)
                TYPE_MONTH_DAY_SEP -> Element(s.type, s.w, s.h, s.x, s.y, buildStaticGlyph(s.w, s.h, "/", s.color, s.tf, s.sevenSeg), animCnt = 1)
                TYPE_STEP_ICON -> Element(s.type, s.w, s.h, s.x, s.y, buildStaticGlyph(s.w, s.h, "S", s.color, s.tf, false), animCnt = 1)
                TYPE_HEART_ICON -> Element(s.type, s.w, s.h, s.x, s.y, buildStaticGlyph(s.w, s.h, "♥", s.color, s.tf, false), animCnt = 1)
                TYPE_BAT_PERCENT -> Element(s.type, s.w, s.h, s.x, s.y, buildStaticGlyph(s.w, s.h, "%", s.color, s.tf, false), animCnt = 1)
                else -> Element(s.type, s.w, s.h, s.x, s.y, buildStaticGlyph(s.w, s.h, "-", s.color, s.tf, false), animCnt = 1)
            }
        }
    }

    private fun buildGlyphStrip(w: Int, h: Int, color: Int, tf: Typeface, sevenSeg: Boolean): ByteArray {
        val glyphs = "-./0123456789:"
        val out = ByteArrayOutputStream()
        for (ch in glyphs) {
            out.write(buildStaticGlyph(w, h, ch.toString(), color, tf, sevenSeg))
        }
        return out.toByteArray()
    }

    private fun buildStaticGlyph(w: Int, h: Int, text: String, color: Int, tf: Typeface, sevenSeg: Boolean): ByteArray {
        val bmp = renderGlyphBitmap(w, h, text, color, tf, sevenSeg)
        val argb = IntArray(w * h)
        bmp.getPixels(argb, 0, w, 0, 0, w, h)
        return rleCompressFrame(packRgb565(argb, w, h), w, h)
    }

    private fun renderGlyphBitmap(w: Int, h: Int, text: String, color: Int, tf: Typeface, sevenSeg: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.BLACK) // black (0x0000) = transparent key on watch
        val safeColor = if (color == Color.BLACK) Color.rgb(24, 24, 24) else color

        if (sevenSeg && text.length == 1 && text[0] in '0'..'9') {
            draw7SegmentDigit(canvas, w.toFloat(), h.toFloat(), text[0] - '0', safeColor)
            return bmp
        }

        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.rgb(18, 18, 18)
            style = Paint.Style.STROKE
            strokeWidth = (h * 0.10f).coerceIn(2f, 5f)
            textSize = h * 0.78f
            textAlign = Paint.Align.CENTER
            typeface = tf
            isFakeBoldText = true
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = safeColor
            style = Paint.Style.FILL
            textSize = h * 0.78f
            textAlign = Paint.Align.CENTER
            typeface = tf
            isFakeBoldText = true
        }
        val fm = fill.fontMetrics
        val baseline = h / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, w / 2f, baseline, stroke)
        canvas.drawText(text, w / 2f, baseline, fill)
        return bmp
    }

    private fun draw7SegmentDigit(canvas: Canvas, w: Float, h: Float, digit: Int, color: Int) {
        // Segments: a(top), b(tr), c(br), d(bot), e(bl), f(tl), g(mid)
        val map = intArrayOf(
            0b1111110, // 0
            0b0110000, // 1
            0b1101101, // 2
            0b1111001, // 3
            0b0110011, // 4
            0b1011011, // 5
            0b1011111, // 6
            0b1110000, // 7
            0b1111111, // 8
            0b1111011  // 9
        )
        val mask = map[digit.coerceIn(0, 9)]
        val t = (min(w, h) * 0.16f).coerceIn(2.5f, 9f)
        val pad = t * 0.7f
        val left = pad
        val right = w - pad
        val top = pad
        val mid = h / 2f
        val bot = h - pad
        val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = Color.argb(30, Color.red(color), Color.green(color), Color.blue(color)); style = Paint.Style.FILL }

        fun hSeg(y: Float, on: Boolean) {
            canvas.drawRoundRect(RectF(left + t * 0.4f, y - t / 2f, right - t * 0.4f, y + t / 2f), t / 2f, t / 2f, if (on) onPaint else offPaint)
        }
        fun vSeg(x: Float, y1: Float, y2: Float, on: Boolean) {
            canvas.drawRoundRect(RectF(x - t / 2f, y1 + t * 0.35f, x + t / 2f, y2 - t * 0.35f), t / 2f, t / 2f, if (on) onPaint else offPaint)
        }
        hSeg(top, (mask and 0b1000000) != 0)
        vSeg(right, top, mid, (mask and 0b0100000) != 0)
        vSeg(right, mid, bot, (mask and 0b0010000) != 0)
        hSeg(bot, (mask and 0b0001000) != 0)
        vSeg(left, mid, bot, (mask and 0b0000100) != 0)
        vSeg(left, top, mid, (mask and 0b0000010) != 0)
        hSeg(mid, (mask and 0b0000001) != 0)
    }

    fun centerCrop360(src: Bitmap): Bitmap {
        val size = min(src.width, src.height)
        val x = (src.width - size) / 2
        val y = (src.height - size) / 2
        val square = Bitmap.createBitmap(src, x, y, size, size)
        return if (size == SCREEN) square else Bitmap.createScaledBitmap(square, SCREEN, SCREEN, true)
    }

    fun decodeUriFrames(context: Context, uri: Uri, maxFrames: Int = 8): List<Bitmap> {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                val drawable = ImageDecoder.decodeDrawable(src)
                if (drawable is AnimatedImageDrawable) {
                    val frames = mutableListOf<Bitmap>()
                    drawable.start()
                    for (i in 0 until maxFrames) {
                        val b = Bitmap.createBitmap(SCREEN, SCREEN, Bitmap.Config.ARGB_8888)
                        val c = Canvas(b)
                        drawable.setBounds(0, 0, SCREEN, SCREEN)
                        drawable.draw(c)
                        frames.add(b)
                        Thread.sleep(90)
                    }
                    drawable.stop()
                    return frames
                }
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)?.let { listOf(centerCrop360(it)) } ?: emptyList()
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private val navPhotoConfig = PhotoEditorConfig(
        dimPercent = 0,
        vignette = false,
        clockPosition = ClockPosition.BOTTOM,
        fontStyle = DigitFontStyle.BOLD,
        showDate = false,
        showSteps = false,
        showHeart = false,
        showBattery = false,
        showTicks = false,
        clockColor = Color.WHITE,
        compactClock = true
    )

    private fun renderNavigationDialBackground(
        osmTile: Bitmap?,
        fastVectorMode: Boolean,
        center: Pair<Double, Double>?,
        routePoints: List<Pair<Double, Double>>,
        nextTurnPoint: Pair<Double, Double>?,
        distanceToTurnM: Double,
        bearingDeg: Float,
        arrow: String,
        distanceLabel: String,
        streetLabel: String,
        etaLabel: String
    ): Bitmap {
        val bmp = Bitmap.createBitmap(SCREEN, SCREEN, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.BLACK)

        val cx = SCREEN / 2f
        val cy = SCREEN * 0.56f

        // 1. Draw Fast Vector AMOLED radar/grid OR heading-up OSM map tile
        if (!fastVectorMode && osmTile != null) {
            val scaledSize = (SCREEN * 1.45f).toInt()
            val scaled = Bitmap.createScaledBitmap(osmTile, scaledSize, scaledSize, true)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                val cm = ColorMatrix().apply {
                    setSaturation(0.25f)
                    postConcat(ColorMatrix(floatArrayOf(
                        -0.62f, 0f, 0f, 0f, 196f,
                        0f, -0.62f, 0f, 0f, 202f,
                        0f, 0f, -0.62f, 0f, 212f,
                        0f, 0f, 0f, 1f, 0f
                    )))
                }
                colorFilter = ColorMatrixColorFilter(cm)
            }
            c.save()
            c.rotate(-bearingDeg, cx, cy)
            c.drawBitmap(scaled, cx - scaledSize / 2f, cy - scaledSize / 2f, paint)
            c.restore()

            val px = IntArray(SCREEN * SCREEN)
            bmp.getPixels(px, 0, SCREEN, 0, 0, SCREEN, SCREEN)
            for (i in px.indices) {
                val col = px[i]
                val r = (col shr 16) and 0xF0
                val g = (col shr 8) and 0xF0
                val b = col and 0xF0
                px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            bmp.setPixels(px, 0, SCREEN, 0, 0, SCREEN, SCREEN)
        } else {
            // Fast 1-second Vector Map: AMOLED black + subtle radar rings & cardinal axis (compresses ~15-25 KB)
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = Color.parseColor("#182834")
            }
            c.drawCircle(cx, cy, 55f, ringPaint)
            c.drawCircle(cx, cy, 110f, ringPaint)
            c.drawLine(cx, 116f, cx, 302f, ringPaint)
            c.drawLine(36f, cy, SCREEN - 36f, cy, ringPaint)
        }

        // 2. Draw heading-up rotated route polyline + next-turn ring
        if (center != null && routePoints.size >= 2) {
            val (cLat, cLon) = center
            val metersPerDegLat = 111_320.0
            val metersPerDegLon = 111_320.0 * kotlin.math.cos(Math.toRadians(cLat)).coerceAtLeast(0.2)
            val pxPerMeter = when {
                distanceToTurnM < 250.0 -> 0.65f
                distanceToTurnM < 900.0 -> 0.42f
                else -> 0.24f
            }

            c.save()
            c.rotate(-bearingDeg, cx, cy)

            val path = android.graphics.Path()
            var started = false
            for ((pLat, pLon) in routePoints) {
                val dxM = (pLon - cLon) * metersPerDegLon
                val dyM = (pLat - cLat) * metersPerDegLat
                val sx = cx + (dxM * pxPerMeter).toFloat()
                val sy = cy - (dyM * pxPerMeter).toFloat()
                if (!started) {
                    path.moveTo(sx, sy)
                    started = true
                } else {
                    path.lineTo(sx, sy)
                }
            }
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 14f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = Color.parseColor("#5500E5FF")
            }
            val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 7f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = Color.parseColor("#00E5FF")
            }
            c.drawPath(path, glowPaint)
            c.drawPath(path, routePaint)

            // Highlight next turn point on map
            nextTurnPoint?.let { (tLat, tLon) ->
                val tx = cx + ((tLon - cLon) * metersPerDegLon * pxPerMeter).toFloat()
                val ty = cy - ((tLat - cLat) * metersPerDegLat * pxPerMeter).toFloat()
                c.drawCircle(tx, ty, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFB300") })
                c.drawCircle(tx, ty, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            }
            c.restore()
        }

        // 3. Heading-up chevron (always points straight ahead = UP)
        val chevron = android.graphics.Path().apply {
            moveTo(cx, cy - 15f)
            lineTo(cx + 12f, cy + 12f)
            lineTo(cx, cy + 5f)
            lineTo(cx - 12f, cy + 12f)
            close()
        }
        c.drawPath(chevron, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00FF9D") })

        // 4. Compact centered Top Turn-by-Turn HUD Banner (safe from circular bezel)
        val hudBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E60D1620") }
        c.drawRoundRect(RectF(56f, 28f, SCREEN - 56f, 114f), 20f, 20f, hudBg)

        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#00E5FF")
            textSize = 38f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        c.drawText(arrow, 88f, 82f, arrowPaint)

        val distPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
        }
        c.drawText(distanceLabel, 116f, 64f, distPaint)

        val etaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#69F0AE")
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        c.drawText(etaLabel, SCREEN - 68f, 64f, etaPaint)

        val streetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B0BEC5")
            textSize = 18f
        }
        val clippedStreet = if (streetLabel.length > 16) streetLabel.take(15) + "…" else streetLabel
        c.drawText(clippedStreet, 116f, 96f, streetPaint)

        // 5. Compact bottom clock bar (~15% height, freeing 85% of screen for map)
        val botBg = Paint().apply { color = Color.parseColor("#080D14") }
        c.drawRect(0f, 304f, SCREEN.toFloat(), SCREEN.toFloat(), botBg)

        return bmp
    }

    fun buildNavigationDial(
        osmTile: Bitmap?,
        fastVectorMode: Boolean = true,
        center: Pair<Double, Double>?,
        routePoints: List<Pair<Double, Double>>,
        nextTurnPoint: Pair<Double, Double>?,
        distanceToTurnM: Double,
        bearingDeg: Float,
        arrow: String,
        distanceLabel: String,
        streetLabel: String,
        etaLabel: String,
        battery: Int = 85
    ): ByteArray {
        val bg = renderNavigationDialBackground(
            osmTile, fastVectorMode, center, routePoints, nextTurnPoint, distanceToTurnM, bearingDeg, arrow, distanceLabel, streetLabel, etaLabel
        )
        return buildPhotoDial(
            bgBitmap = bg,
            accentColor = Color.parseColor("#00E5FF"),
            layout = WatchFaceLayout.COMPACT_PHOTO,
            style = WatchFaceStyle.PHOTO,
            photoConfig = navPhotoConfig
        )
    }

    fun renderNavigationPreview(
        osmTile: Bitmap?,
        fastVectorMode: Boolean = true,
        center: Pair<Double, Double>?,
        routePoints: List<Pair<Double, Double>>,
        nextTurnPoint: Pair<Double, Double>?,
        distanceToTurnM: Double,
        bearingDeg: Float,
        arrow: String,
        distanceLabel: String,
        streetLabel: String,
        etaLabel: String,
        battery: Int = 85
    ): Bitmap {
        val bg = renderNavigationDialBackground(
            osmTile, fastVectorMode, center, routePoints, nextTurnPoint, distanceToTurnM, bearingDeg, arrow, distanceLabel, streetLabel, etaLabel
        )
        return renderPreviewComposite(
            style = WatchFaceStyle.PHOTO,
            bgFrame = bg,
            layout = WatchFaceLayout.COMPACT_PHOTO,
            accentColor = Color.parseColor("#00E5FF"),
            photoConfig = navPhotoConfig,
            telemetry = PreviewTelemetry(battery = battery)
        )
    }
}
