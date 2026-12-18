package ir.khamooshi.app.ui.theme

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.provider.Settings
import android.util.LruCache
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The palette of the current screen: day for home and lists, night for block and emergency. */
val LocalPalette = staticCompositionLocalOf { DayPalette }

/**
 * Soft shadows drawn into small bitmaps on a software canvas, so both shadows look the same from
 * Android 8 up (no elevation, no newer APIs). Bitmaps are drawn at a quarter size (the blur hides
 * it) and shared between items of the same size, so long lists scroll smoothly.
 */
private object ShadowCache {
    private const val SCALE = 0.25f

    private data class Key(
        val w: Int, val h: Int, val radius: Int, val dark: Int, val light: Int,
        val offset: Int, val blur: Int, val inner: Boolean,
    )

    private val cache = object : LruCache<Key, ImageBitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.width * value.height * 4
    }

    fun outer(size: Size, radius: Float, dark: Color, light: Color, offset: Float, blur: Float): ImageBitmap {
        val key = Key(size.width.roundToInt(), size.height.roundToInt(), radius.roundToInt(),
            dark.toArgb(), light.toArgb(), offset.roundToInt(), blur.roundToInt(), inner = false)
        cache.get(key)?.let { return it }
        val pad = offset + blur
        val bmp = Bitmap.createBitmap(
            ceil((size.width + 2 * pad) * SCALE).toInt().coerceAtLeast(1),
            ceil((size.height + 2 * pad) * SCALE).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = android.graphics.Canvas(bmp)
        canvas.scale(SCALE, SCALE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter((blur / 2f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        }
        paint.color = light.toArgb()
        canvas.drawRoundRect(RectF(pad - offset, pad - offset, pad - offset + size.width, pad - offset + size.height), radius, radius, paint)
        paint.color = dark.toArgb()
        canvas.drawRoundRect(RectF(pad + offset, pad + offset, pad + offset + size.width, pad + offset + size.height), radius, radius, paint)
        return bmp.asImageBitmap().also { cache.put(key, it) }
    }

    fun inner(size: Size, radius: Float, dark: Color, light: Color, offset: Float, blur: Float): ImageBitmap {
        val key = Key(size.width.roundToInt(), size.height.roundToInt(), radius.roundToInt(),
            dark.toArgb(), light.toArgb(), offset.roundToInt(), blur.roundToInt(), inner = true)
        cache.get(key)?.let { return it }
        val bmp = Bitmap.createBitmap(
            ceil(size.width * SCALE).toInt().coerceAtLeast(1),
            ceil(size.height * SCALE).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        val canvas = android.graphics.Canvas(bmp)
        canvas.scale(SCALE, SCALE)
        val shape = Path().apply {
            addRoundRect(RectF(0f, 0f, size.width, size.height), radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(shape)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter((blur / 2f).coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        }
        fun frame(dx: Float, color: Color) {
            val big = blur * 3
            val p = Path().apply {
                fillType = Path.FillType.EVEN_ODD
                addRect(-big, -big, size.width + big, size.height + big, Path.Direction.CW)
                addRoundRect(RectF(dx, dx, size.width + dx, size.height + dx), radius, radius, Path.Direction.CW)
            }
            paint.color = color.toArgb()
            canvas.drawPath(p, paint)
        }
        frame(offset, dark) // dark band at the top-left inner edge
        frame(-offset, light) // light band at the bottom-right inner edge
        return bmp.asImageBitmap().also { cache.put(key, it) }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawScaled(img: ImageBitmap, topLeft: Offset, size: Size) {
    drawImage(
        img,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(img.width, img.height),
        dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        filterQuality = FilterQuality.Low,
    )
}

/** A surface moulded out of the background, lit from the top left. Always keeps its 1dp border. */
fun Modifier.raised(p: Palette, radius: Dp = 24.dp, focused: Boolean = false): Modifier = drawWithCache {
    val r = radius.toPx()
    val off = 9.dp.toPx()
    val blur = 20.dp.toPx()
    val shadow = ShadowCache.outer(size, r, p.darkShadow, p.lightShadow, off, blur)
    val pad = off + blur
    val fill = Brush.linearGradient(listOf(p.raisedStart, p.raisedEnd), Offset.Zero, Offset(size.width, size.height))
    val border = 1.dp.toPx()
    onDrawBehind {
        drawScaled(shadow, Offset(-pad, -pad), Size(size.width + 2 * pad, size.height + 2 * pad))
        drawRoundRect(fill, cornerRadius = CornerRadius(r))
        drawRoundRect(p.raisedBorder, cornerRadius = CornerRadius(r), style = Stroke(border))
        if (focused) drawFocusRing(p, r)
    }
}

/** A surface pressed into the background: inputs, and raised surfaces while pressed. */
fun Modifier.pressed(p: Palette, radius: Dp = 24.dp, focused: Boolean = false): Modifier = drawWithCache {
    val r = radius.toPx()
    val inner = ShadowCache.inner(size, r, p.darkShadow, p.lightShadow, 5.dp.toPx(), 10.dp.toPx())
    val border = 1.dp.toPx()
    onDrawBehind {
        drawRoundRect(p.pressed, cornerRadius = CornerRadius(r))
        drawScaled(inner, Offset.Zero, size)
        drawRoundRect(p.inputBorder, cornerRadius = CornerRadius(r), style = Stroke(border))
        if (focused) drawFocusRing(p, r)
    }
}

/** The orange primary button surface. */
fun Modifier.primary(p: Palette, radius: Dp = 22.dp, isPressed: Boolean = false, focused: Boolean = false): Modifier =
    drawWithCache {
        val r = radius.toPx()
        val off = 9.dp.toPx()
        val blur = 20.dp.toPx()
        val shadow = if (isPressed) null else ShadowCache.outer(size, r, p.darkShadow, p.lightShadow, off, blur)
        val pad = off + blur
        val fill = Brush.linearGradient(listOf(PrimaryStart, PrimaryEnd), Offset.Zero, Offset(size.width, size.height))
        onDrawBehind {
            shadow?.let { drawScaled(it, Offset(-pad, -pad), Size(size.width + 2 * pad, size.height + 2 * pad)) }
            drawRoundRect(fill, cornerRadius = CornerRadius(r))
            if (isPressed) drawRoundRect(Color.Black.copy(alpha = 0.10f), cornerRadius = CornerRadius(r))
            if (focused) drawFocusRing(p, r)
        }
    }

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFocusRing(p: Palette, r: Float) {
    val gap = 4.dp.toPx()
    drawRoundRect(
        p.accent,
        topLeft = Offset(-gap, -gap),
        size = Size(size.width + 2 * gap, size.height + 2 * gap),
        cornerRadius = CornerRadius(r + gap),
        style = Stroke(2.dp.toPx()),
    )
}

/** Raised at rest, pressed while touched, with a visible focus ring. */
@Composable
fun Modifier.neuInteractive(p: Palette, interaction: MutableInteractionSource, radius: Dp = 24.dp): Modifier {
    val isPressed by interaction.collectIsPressedAsState()
    val isFocused by interaction.collectIsFocusedAsState()
    return if (isPressed) pressed(p, radius, isFocused) else raised(p, radius, isFocused)
}

/** True when the user turned off animations in the system settings. */
@Composable
fun animationsOff(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}
