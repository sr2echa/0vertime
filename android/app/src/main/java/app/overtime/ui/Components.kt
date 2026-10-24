package app.overtime.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** cubic-bezier(.23,1,.32,1), the design's one easing curve. */
val Ease = CubicBezierEasing(.23f, 1f, .32f, 1f)

@Composable
fun Txt(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, style.copy(color = color, textAlign = align ?: TextAlign.Unspecified), maxLines = maxLines, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

@Composable
fun Ic(icon: ImageVector, size: Int = 20, tint: Color = T.ink, modifier: Modifier = Modifier) =
    Image(icon, null, modifier.size(size.dp), colorFilter = ColorFilter.tint(tint))

/** Tap target with the design's press feedback (scale down, 140ms), no ripple. */
fun Modifier.press(onClick: () -> Unit, enabled: Boolean = true, scale: Float = .97f): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    val down = src.collectIsPressedAsState().value
    val s = animateFloatAsState(if (down && enabled) scale else 1f, tween(140, easing = Ease), label = "press").value
    this.scale(s).clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick)
}


/** fadeUp: 360ms, rises 10dp while fading in. Wrap each screen's root. */
@Composable
fun FadeUp(key: Any? = Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val p = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { p.animateTo(1f, tween(360, easing = Ease)) }
    val px = with(LocalDensity.current) { 10.dp.toPx() }
    Box(modifier.graphicsLayer { alpha = p.value; translationY = (1f - p.value) * px }) { content() }
}

private val iconCache = android.util.LruCache<String, ImageBitmap>(96)
private val greyscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

private fun loadIcon(ctx: android.content.Context, pkg: String, px: Int): ImageBitmap? {
    val key = "$pkg@$px"
    iconCache.get(key)?.let { return it }
    return runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(px, px).asImageBitmap() }.getOrNull()?.also { iconCache.put(key, it) }
}

/** The app's real launcher icon. Falls back to the serif initials tile when the app isn't installed. A locked app is greyed out. */
@Composable
fun AppTile(pkg: String?, ini: String, size: Int, on: Boolean = true, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val px = (size * LocalDensity.current.density).toInt().coerceAtLeast(1)
    val icon = remember(pkg, px) { pkg?.let { loadIcon(ctx, it, px) } }
    if (icon != null) {
        val shape = RoundedCornerShape((size * .34f).dp)
        Image(
            icon, null, modifier.size(size.dp).clip(shape).border(1.dp, if (on) T.line2 else T.line, shape).alpha(if (on) 1f else .45f),
            colorFilter = if (on) null else greyscale,
        )
        return
    }
    Box(
        modifier.size(size.dp).clip(RoundedCornerShape((size * .34f).dp))
            .background(T.s2).border(1.dp, if (on) T.line2 else T.line, RoundedCornerShape((size * .34f).dp)),
        contentAlignment = Alignment.Center,
    ) { Txt(ini, serif((size * .42f).toInt()), if (on) T.ink else T.mute3) }
}

@Composable
fun Card(modifier: Modifier = Modifier, pad: PaddingValues = PaddingValues(16.dp), content: @Composable () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(T.s2).border(1.dp, T.line, RoundedCornerShape(24.dp)).padding(pad)) { content() }
}

enum class BtnKind { Primary, Secondary, Dark }

@Composable
fun Btn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: BtnKind = BtnKind.Primary, height: Int = 58, enabled: Boolean = true, bg: Color? = null) {
    val (b, f, border) = when (kind) {
        BtnKind.Primary -> Triple(bg ?: T.acc, T.onAcc, null)
        BtnKind.Secondary -> Triple(T.s2, T.ink, BorderStroke(1.dp, T.line2))
        BtnKind.Dark -> Triple(T.onAcc, T.ink, null)
    }
    Box(
        modifier.fillMaxWidth().height(height.dp).alpha(if (enabled) 1f else .35f).press(onClick, enabled)
            .clip(CircleShape).background(b).let { if (border != null) it.border(border, CircleShape) else it },
        contentAlignment = Alignment.Center,
    ) { Txt(text, serif(21), f) }
}

@Composable
fun GhostBtn(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().height(44.dp).press(onClick, scale = .985f), contentAlignment = Alignment.Center) { Txt(text, sans(15, 500), T.mute2) }

@Composable
fun BackRow(label: String, icon: ImageVector, onClick: () -> Unit) =
    Row(Modifier.height(44.dp).press(onClick, scale = .985f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Ic(icon, 20, T.mute2); Txt(label, sans(15, 500), T.mute2)
    }

@Composable
fun RoundBtn(icon: ImageVector, onClick: () -> Unit, size: Int = 54, small: Boolean = false, enabled: Boolean = true) {
    val m = Modifier.size(size.dp).alpha(if (enabled) 1f else .3f).press(onClick, enabled).clip(CircleShape)
    Box(
        if (small) m.background(T.line3) else m.background(T.s2).border(1.dp, T.line2, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Ic(icon, if (small) 16 else 22, T.ink) }
}

@Composable
fun Pill(label: String, on: Boolean, onClick: () -> Unit, small: Boolean = false, modifier: Modifier = Modifier) {
    val h = if (small) 32 else 44
    Box(
        modifier.height(h.dp).press(onClick).clip(CircleShape)
            .background(if (on) T.acc else T.s2).let { if (on) it else it.border(1.dp, T.line2, CircleShape) }
            .padding(horizontal = if (small) 12.dp else 16.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(label, sans(if (small) 12 else 14, 600), if (on) T.onAcc else T.ink) }
}

@Composable
fun Toggle(on: Boolean) {
    val x = animateDpAsState(if (on) 20.dp else 0.dp, tween(240, easing = Ease), label = "knob").value
    Box(Modifier.size(50.dp, 30.dp).clip(CircleShape).background(if (on) T.acc else T.line2).padding(3.dp)) {
        Box(Modifier.offset(x).size(24.dp).clip(CircleShape).background(T.paper))
    }
}

@Composable
fun ToggleRow(label: String, sub: String, on: Boolean, onClick: () -> Unit, minHeight: Int = 62, divider: Boolean = true) {
    Column {
        if (divider) HLine()
        Row(
            Modifier.fillMaxWidth().height(minHeight.dp).clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) { Txt(label, sans(16, 500), T.ink); Txt(sub, sans(13), T.mute2, Modifier.padding(top = 2.dp)) }
            Toggle(on)
        }
    }
}

@Composable
fun HLine(color: Color = T.line3, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(color))

/** Thin progress bar: track line2, fill acc/neg. */
@Composable
fun Track(frac: Float, color: Color, h: Int = 4, modifier: Modifier = Modifier, animate: Boolean = true) {
    val f = if (animate) animateFloatAsState(frac.coerceIn(0f, 1f), tween(600, easing = Ease), label = "track").value else frac.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(h.dp).clip(CircleShape).background(T.line2)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(CircleShape).background(color))
    }
}

@Composable
fun Bar(w: Int, h: Dp, color: Color) = Box(Modifier.width(w.dp).height(h).clip(CircleShape).background(color))

/** Vertical bar chart: last bar in accent, labelled under each bar. */
@Composable
fun Bars(values: List<Int>, labels: List<String>, chartH: Int, barW: Int = 20, maxV: Int = (values.maxOrNull() ?: 1).coerceAtLeast(1)) {
    Row(Modifier.fillMaxWidth().height((chartH + 28).dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
                Bar(barW, ((v.toFloat() / maxV * chartH).coerceAtLeast(6f)).dp, if (i == values.lastIndex) T.acc else T.line2)
                Txt(labels.getOrElse(i) { "" }, sans(12, 500), T.mute2)
            }
        }
    }
}

fun Modifier.dashedTop(color: Color): Modifier = drawBehind {
    drawLine(color, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
}

fun Modifier.circle(color: Color) = this.clip(CircleShape).background(color)
fun Modifier.ring(color: Color, w: Dp = 1.dp) = this.border(w, color, CircleShape)
