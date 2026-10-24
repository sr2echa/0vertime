package app.overtime.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.overtime.R

/** Design tokens, ported 1:1 from the CSS variables in design/Phone5.dc.html. */
@Immutable
class Tokens(
    val dark: Boolean,
    val bg: Color, val bg2: Color, val s1: Color, val s2: Color,
    val line: Color, val line2: Color, val line3: Color,
    val ink: Color, val ink2: Color, val mute: Color, val mute2: Color, val mute3: Color,
    val acc: Color, val accT: Color, val accP: Color, val accD: Color, val onAcc: Color,
    val paper: Color, val neg: Color, val gold: Color, val f1: Color, val f2: Color, val f3: Color,
)

private fun c(hex: Long) = Color(0xFF000000 or hex)

/** name, dark [acc, accT, accP, accD, onAcc], light [acc, accT, accP, accD, onAcc] */
class Accent(val key: String, val label: String, val dark: List<Color>, val light: List<Color>)

val Accents = listOf(
    Accent("champagne", "Champagne", listOf(c(0xd9c58f), c(0xe6d7ac), c(0xf1e7c9), c(0xa8935f), c(0x17160f)), listOf(c(0x8a6a28), c(0x7a5c1f), c(0xe9dcb8), c(0x5e4716), c(0xffffff))),
    Accent("sage", "Sage", listOf(c(0x9fc3a8), c(0xb5d3bc), c(0xd7e8db), c(0x6f9a7b), c(0x101a13)), listOf(c(0x3f6b4f), c(0x365d45), c(0xcfe2d5), c(0x284536), c(0xffffff))),
    Accent("clay", "Clay", listOf(c(0xe3a08a), c(0xedb7a5), c(0xf5d6cb), c(0xb87360), c(0x1f0f0a)), listOf(c(0xb0533a), c(0x9c452e), c(0xf1cabd), c(0x7d3523), c(0xffffff))),
    Accent("sky", "Sky", listOf(c(0x8fb4d9), c(0xa9c7e4), c(0xcfe0f0), c(0x6489ae), c(0x0c1520)), listOf(c(0x2f5f8f), c(0x285381), c(0xc6d9ec), c(0x1c3f62), c(0xffffff))),
    Accent("lavender", "Lavender", listOf(c(0xb6a8dc), c(0xc8bde8), c(0xe0d9f3), c(0x8a7bb8), c(0x15112a)), listOf(c(0x5b4a96), c(0x4f4086), c(0xd8d0ee), c(0x3b2e6b), c(0xffffff))),
    Accent("ink", "Ink", listOf(c(0xe8e6e1), c(0xe8e6e1), c(0xcdcbc6), c(0xa09e99), c(0x151515)), listOf(c(0x1d1c1a), c(0x1d1c1a), c(0xcdc9c0), c(0x3a3835), c(0xf8f6f2))),
)

fun accentOf(key: String) = Accents.firstOrNull { it.key == key } ?: Accents[0]

fun tokens(dark: Boolean, accentKey: String): Tokens {
    val a = accentOf(accentKey).let { if (dark) it.dark else it.light }
    return if (dark) Tokens(
        true, c(0x151515), c(0x101010), c(0x1b1b1b), c(0x212121), c(0x2d2d2d), c(0x3b3b3b), c(0x242424),
        c(0xe8e6e1), c(0xcdcbc6), c(0xa09e99), c(0x8b8984), c(0x6c6a66),
        a[0], a[1], a[2], a[3], a[4], c(0xece9e2), c(0xe3a090), c(0xd9c58f), c(0x2b5444), c(0x1d3d31), c(0x112a21),
    ) else Tokens(
        false, c(0xf1efea), c(0xe8e5df), c(0xe8e5df), c(0xf8f6f2), c(0xdedbd4), c(0xcdc9c0), c(0xe5e2db),
        c(0x1d1c1a), c(0x3a3835), c(0x625f5a), c(0x6d6a64), c(0x98948d),
        a[0], a[1], a[2], a[3], a[4], c(0xf8f6f2), c(0xa5503f), c(0xd9c58f), c(0x2b5444), c(0x1d3d31), c(0x112a21),
    )
}

val LocalTokens = staticCompositionLocalOf { tokens(true, "champagne") }
val T: Tokens @Composable get() = LocalTokens.current

@Composable
fun OvertimeTheme(dark: Boolean, accent: String, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalTokens provides tokens(dark, accent), content = content)

// ---- type -------------------------------------------------------------------------------------

val Serif = FontFamily(
    Font(R.font.instrument_serif_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
)

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun variable(res: Int, w: Int) = Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val Sans = FontFamily(listOf(400, 500, 600, 700).map { variable(R.font.geist, it) })
val Mono = FontFamily(listOf(500, 600, 700).map { variable(R.font.geist_mono, it) })

/** Italic Instrument Serif, the design's display face. `track` is CSS letter-spacing in em. */
fun serif(size: Int, track: Float = 0f, line: Float? = null, italic: Boolean = true) = TextStyle(
    fontFamily = Serif, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, fontSize = size.sp,
    letterSpacing = track.em, lineHeight = if (line != null) (size * line).sp else TextUnit.Unspecified,
)

fun sans(size: Float, weight: Int = 400, line: Float? = null) = TextStyle(
    fontFamily = Sans, fontWeight = FontWeight(weight), fontSize = size.sp,
    lineHeight = if (line != null) (size * line).sp else TextUnit.Unspecified,
)

fun sans(size: Int, weight: Int = 400, line: Float? = null) = sans(size.toFloat(), weight, line)

fun mono(size: Int, weight: Int = 500, track: Float = 0f) = TextStyle(
    fontFamily = Mono, fontWeight = FontWeight(weight), fontSize = size.sp, letterSpacing = track.em,
)
