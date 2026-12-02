package az.adiak.teammaker.mobile.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * Port of assets/css/tokens.css (ADIAK Design System 1.0 — Purple Edition).
 * Every value below maps 1:1 to an --adia-* custom property, so the native
 * client and the web client stay visually identical. Do not invent colours
 * here: change tokens.css first, then this file.
 */

@Immutable
data class AdiakColors(
    val isDark: Boolean,
    val primary: Color,
    val primaryText: Color,
    val primaryStrong: Color,
    val primaryFill: Color,
    val primaryFillHover: Color,
    val primaryFillPressed: Color,
    val onPrimary: Color,
    val primaryLight: Color,
    val brandMark: Color,
    val brandFold: Color,
    val primaryWash: Color,
    val text: Color,
    val secondary: Color,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSunken: Color,
    val border: Color,
    val borderStrong: Color,
    val borderInput: Color,
    val success: Color,
    val successBg: Color,
    val warning: Color,
    val warningBg: Color,
    val danger: Color,
    val dangerBg: Color,
    val info: Color,
    val infoBg: Color,
    val onStatus: Color,
    val focus: Color,
    val overlay: Color,
    val chart1: Color,
    val chartFill: Color,
    val chartGrid: Color,
    val gradientBrand: List<Color>,
    val gradientDecor: List<Color>,
    val gradientCanvas: List<Color>,
    val navActiveBg: Color,
    val navActiveText: Color,
    val navHoverBg: Color,
    val chipBg: Color,
    val chipText: Color,
    val bubbleInBg: Color,
    val bubbleInText: Color,
    val bubbleOutBg: Color,
    val bubbleOutText: Color,
)

val LightAdiakColors = AdiakColors(
    isDark = false,
    primary = Color(0xFF7959D6),
    primaryText = Color(0xFF6846C9),
    primaryStrong = Color(0xFF6846C9),
    primaryFill = Color(0xFF7959D6),
    primaryFillHover = Color(0xFF6846C9),
    primaryFillPressed = Color(0xFF5A3BB5),
    onPrimary = Color(0xFFFFFFFF),
    primaryLight = Color(0xFFEDE9FE),
    brandMark = Color(0xFF7959D6),
    brandFold = Color(0xFF6846C9),
    primaryWash = Color(0xFFF6F3FE),
    text = Color(0xFF1F2937),
    secondary = Color(0xFF5B6478),
    background = Color(0xFFF4F1FD),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFFFFFFF),
    surfaceSunken = Color(0xFFF8F6FE),
    border = Color(0xFFE8E5F1),
    borderStrong = Color(0xFFD8D2E5),
    borderInput = Color(0xFF857C9F),
    success = Color(0xFF0F7A50),
    successBg = Color(0xFFE6F4EE),
    warning = Color(0xFF94570A),
    warningBg = Color(0xFFFDF3E2),
    danger = Color(0xFFB4233A),
    dangerBg = Color(0xFFFCE9EC),
    info = Color(0xFF3A5EA8),
    infoBg = Color(0xFFE8EEFA),
    onStatus = Color(0xFFFFFFFF),
    focus = Color(0xFF6846C9),
    overlay = Color(0x7A181227),
    chart1 = Color(0xFF7959D6),
    chartFill = Color(0x297959D6),
    chartGrid = Color(0xFFE8E5F1),
    gradientBrand = listOf(Color(0xFF7959D6), Color(0xFF6846C9)),
    gradientDecor = listOf(Color(0xFF7959D6), Color(0xFFA98FF8)),
    gradientCanvas = listOf(Color(0xFFF4F1FD), Color(0xFFEEE8FD)),
    navActiveBg = Color(0xFF7959D6),
    navActiveText = Color(0xFFFFFFFF),
    navHoverBg = Color(0xFFF6F3FE),
    chipBg = Color(0xFFEDE9FE),
    chipText = Color(0xFF6846C9),
    bubbleInBg = Color(0xFFFFFFFF),
    bubbleInText = Color(0xFF1F2937),
    bubbleOutBg = Color(0xFF7959D6),
    bubbleOutText = Color(0xFFFFFFFF),
)

val DarkAdiakColors = AdiakColors(
    isDark = true,
    primary = Color(0xFFB39CF5),
    primaryText = Color(0xFFB39CF5),
    primaryStrong = Color(0xFFC9B8FA),
    primaryFill = Color(0xFF7959D6),
    primaryFillHover = Color(0xFF6846C9),
    primaryFillPressed = Color(0xFF5A3BB5),
    onPrimary = Color(0xFFFFFFFF),
    primaryLight = Color(0xFF3A3566),
    brandMark = Color(0xFFB39CF5),
    brandFold = Color(0xFF7959D6),
    primaryWash = Color(0xFF2C2E4D),
    text = Color(0xFFF3F2FA),
    secondary = Color(0xFFB4B7CC),
    background = Color(0xFF1C1F38),
    surface = Color(0xFF262A42),
    surfaceRaised = Color(0xFF2F334C),
    surfaceSunken = Color(0xFF22253D),
    border = Color(0xFF363B57),
    borderStrong = Color(0xFF454A68),
    borderInput = Color(0xFF868BAB),
    success = Color(0xFF4FCB93),
    successBg = Color(0xFF1E3A3A),
    warning = Color(0xFFF0B95F),
    warningBg = Color(0xFF3D3424),
    danger = Color(0xFFFF8797),
    dangerBg = Color(0xFF432A3A),
    info = Color(0xFF90AEF5),
    infoBg = Color(0xFF27325A),
    onStatus = Color(0xFF1C1F38),
    focus = Color(0xFFC9B8FA),
    overlay = Color(0xA3080914),
    chart1 = Color(0xFFB39CF5),
    chartFill = Color(0x2EB39CF5),
    chartGrid = Color(0xFF363B57),
    gradientBrand = listOf(Color(0xFF7959D6), Color(0xFF6846C9)),
    gradientDecor = listOf(Color(0xFF4932A7), Color(0xFF7959D6)),
    gradientCanvas = listOf(Color(0xFF1C1F38), Color(0xFF211F42)),
    navActiveBg = Color(0xFF7959D6),
    navActiveText = Color(0xFFFFFFFF),
    navHoverBg = Color(0xFF2C2E4D),
    chipBg = Color(0xFF3A3566),
    chipText = Color(0xFFB39CF5),
    bubbleInBg = Color(0xFF2F334C),
    bubbleInText = Color(0xFFF3F2FA),
    bubbleOutBg = Color(0xFF7959D6),
    bubbleOutText = Color(0xFFFFFFFF),
)

/** Spacing scale — --adia-space-* */
object AdiakSpace {
    val s1 = 4
    val s2 = 8
    val s3 = 12
    val s4 = 16
    val s6 = 24
    val s8 = 32
    val s12 = 48
}

/** Corner radii — --adia-radius-* */
object AdiakRadius {
    val control = 10
    val card = 14
    val dialog = 16
    val pill = 999
}

object AdiakSizes {
    val controlHeight = 40
    val controlHeightTouch = 44
    val icon = 20
}

val LocalAdiakColors = staticCompositionLocalOf { LightAdiakColors }
