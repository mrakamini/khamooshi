package ir.khamooshi.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import ir.khamooshi.app.R

/** Design tokens from the brief. Day for home and lists, night for the block screen. */
data class Palette(
    val background: Color,
    val raisedStart: Color,
    val raisedEnd: Color,
    val raisedBorder: Color,
    val darkShadow: Color,
    val lightShadow: Color,
    val pressed: Color,
    val inputBorder: Color,
    val text: Color,
    val secondaryText: Color,
    val accent: Color,
)

val DayPalette = Palette(
    background = Color(0xFFE5EAF0), raisedStart = Color(0xFFF0F4F8), raisedEnd = Color(0xFFDDE4EC),
    raisedBorder = Color(0xFFF8FAFC), darkShadow = Color(0xFFBAC6D3), lightShadow = Color(0xFFFFFFFF),
    pressed = Color(0xFFDDE4EB), inputBorder = Color(0xFFC3CEDA), text = Color(0xFF22323F),
    secondaryText = Color(0xFF4F6373), accent = Color(0xFFA85A00),
)

val NightPalette = Palette(
    background = Color(0xFF26323C), raisedStart = Color(0xFF33424E), raisedEnd = Color(0xFF25313B),
    raisedBorder = Color(0xFF43545F), darkShadow = Color(0xFF182129), lightShadow = Color(0xFF34434F),
    pressed = Color(0xFF222D36), inputBorder = Color(0xFF3A4955), text = Color(0xFFEEF2F5),
    secondaryText = Color(0xFFAEBFCB), accent = Color(0xFFFFB547),
)

val PrimaryStart = Color(0xFFFFB547)
val PrimaryEnd = Color(0xFFF0962A)
val OnPrimary = Color(0xFF2A1B05)

private fun vazir(weight: Int) = Font(
    R.font.vazirmatn,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Vazirmatn = FontFamily(vazir(400), vazir(500), vazir(700), vazir(800))

private val base = TextStyle(fontFamily = Vazirmatn)
private val KhamooshiTypography = Typography(
    displaySmall = base.copy(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 52.sp),
    headlineMedium = base.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 46.sp),
    titleLarge = base.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    titleMedium = base.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp),
    bodyLarge = base.copy(fontSize = 17.sp, lineHeight = 30.sp),
    bodyMedium = base.copy(fontSize = 15.sp, lineHeight = 26.sp),
    labelLarge = base.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
    labelMedium = base.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
)

/** Always right-to-left and always the given palette, whatever the system theme is. */
@Composable
fun KhamooshiTheme(night: Boolean, content: @Composable () -> Unit) {
    val p = if (night) NightPalette else DayPalette
    val scheme = if (night) {
        darkColorScheme(
            background = p.background, surface = p.raisedStart, onBackground = p.text, onSurface = p.text,
            onSurfaceVariant = p.secondaryText, primary = PrimaryStart, onPrimary = OnPrimary,
            surfaceVariant = p.pressed, outline = p.inputBorder,
        )
    } else {
        lightColorScheme(
            background = p.background, surface = p.raisedStart, onBackground = p.text, onSurface = p.text,
            onSurfaceVariant = p.secondaryText, primary = p.accent, onPrimary = Color.White,
            surfaceVariant = p.pressed, outline = p.inputBorder,
        )
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = KhamooshiTypography, content = content)
    }
}
