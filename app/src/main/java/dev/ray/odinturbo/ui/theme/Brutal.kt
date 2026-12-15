package dev.ray.odinturbo.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ray.odinturbo.R

/** Neo-brutalist design tokens. */
object Brutal {
    val Cream = Color(0xFFFFF4DE)
    val Card = Color(0xFFFFFFFF)
    val Ink = Color(0xFF111111)
    val Muted = Color(0xFF3D3D3D)
    val Orange = Color(0xFFFF8A3D)   // turbo
    val Cyan = Color(0xFF4CC9F0)     // macro
    val Yellow = Color(0xFFFFD23F)   // nav rail, secondary buttons
    val Red = Color(0xFFFF5C5C)      // record
    val Focus = Color(0xFF6C2BFF)    // gamepad focus ring only

    val BorderWidth = 3.dp
    val Shadow = 5.dp
    val Radius = 8.dp
}

// Bundled variable fonts: the weight axis must be set explicitly, or every weight renders thin.
@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, w: Int) =
    Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

val SpaceGrotesk = FontFamily(
    variable(R.font.space_grotesk, 500),
    variable(R.font.space_grotesk, 600),
    variable(R.font.space_grotesk, 700),
)

val Inter = FontFamily(
    variable(R.font.inter, 400),
    variable(R.font.inter, 500),
    variable(R.font.inter, 600),
    variable(R.font.inter, 700),
)

// Sized for the Odin 3 screen (~835 x 470 dp in landscape).
object BrutalType {
    val Display = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 42.sp, color = Brutal.Ink)
    val Title = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 28.sp, color = Brutal.Ink)
    val Heading = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 22.sp, color = Brutal.Ink)
    val Label = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 18.sp, color = Brutal.Ink)
    val Body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 18.sp, color = Brutal.Ink)
    val BodyMuted = Body.copy(color = Brutal.Muted, fontSize = 13.sp)
    val Small = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 15.sp, color = Brutal.Muted)
    val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 15.sp, color = Brutal.Ink)
}

@Composable
fun BrutalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Brutal.Ink, onPrimary = Brutal.Card,
            secondary = Brutal.Yellow, onSecondary = Brutal.Ink,
            background = Brutal.Cream, onBackground = Brutal.Ink,
            surface = Brutal.Card, onSurface = Brutal.Ink,
        ),
    ) {
        // Inside MaterialTheme, which would otherwise provide its ripple.
        CompositionLocalProvider(LocalIndication provides BrutalIndication(), content = content)
    }
}

/**
 * Card / button / chip look: [fill], a 3 dp black border and a hard black shadow offset
 * down-right (no blur). The shadow sits inside this element's bounds (end/bottom padding),
 * so parents that clip don't cut it off. When [pressed] the face moves onto its shadow.
 */
fun Modifier.brutalBorder(
    fill: Color = Brutal.Card,
    radius: Dp = Brutal.Radius,
    shadow: Dp = Brutal.Shadow,
    border: Dp = Brutal.BorderWidth,
    pressed: Boolean = false,
): Modifier {
    val move = if (pressed) shadow - 1.dp else 0.dp
    val visibleShadow = shadow - move
    return this
        .padding(start = move, top = move, end = visibleShadow, bottom = visibleShadow)
        .drawBehind {
            val r = CornerRadius(radius.toPx())
            val s = visibleShadow.toPx()
            val bw = border.toPx()
            if (s > 0f) drawRoundRect(Brutal.Ink, topLeft = Offset(s, s), size = size, cornerRadius = r)
            drawRoundRect(fill, size = size, cornerRadius = r)
            drawRoundRect(
                Brutal.Ink, topLeft = Offset(bw / 2, bw / 2),
                size = Size(size.width - bw, size.height - bw),
                cornerRadius = CornerRadius((radius.toPx() - bw / 2).coerceAtLeast(0f)),
                style = Stroke(bw),
            )
        }
}

@Composable
fun BrutalCard(
    modifier: Modifier = Modifier,
    fill: Color = Brutal.Card,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.brutalBorder(fill, radius = 10.dp, shadow = 6.dp).padding(contentPadding), content = content)
}

@Composable
fun BrutalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = Brutal.Yellow,
    enabled: Boolean = true,
    style: TextStyle = BrutalType.Label,
    leading: (@Composable () -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .brutalBorder(if (enabled) fill else Color(0xFFE6E0D2), radius = 8.dp, shadow = 4.dp, pressed = pressed)
            .clickable(source, indication = BrutalIndication(pressTint = false), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        if (leading != null) { leading(); androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp)) }
        Text(text, style = style.copy(color = if (enabled) Brutal.Ink else Brutal.Muted), textAlign = TextAlign.Center)
    }
}

/** Small label chip; [fill] accent, black text. */
@Composable
fun BrutalChip(text: String, modifier: Modifier = Modifier, fill: Color = Brutal.Card, style: TextStyle = BrutalType.Label) {
    Box(
        modifier.brutalBorder(fill, radius = 6.dp, shadow = 3.dp, border = 2.5.dp)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = style) }
}

@Composable
fun Badge(text: String, fill: Color, modifier: Modifier = Modifier) =
    BrutalChip(text, modifier, fill, BrutalType.Small.copy(color = Brutal.Ink, fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 13.sp))

/** Square-ish on/off switch with a black border. */
@Composable
fun BrutalSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, onColor: Color = Brutal.Orange) {
    Box(
        modifier
            .size(width = 64.dp, height = 38.dp)
            .brutalBorder(if (checked) onColor else Brutal.Card, radius = 8.dp, shadow = 3.dp)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) }
            .padding(5.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(22.dp).background(Brutal.Ink, RoundedCornerShape(4.dp)))
    }
}

/** Segmented control: the selected option is filled with [accent]. */
@Composable
fun <T> Segmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Brutal.Orange,
) {
    Row(modifier.brutalBorder(Brutal.Card, radius = 8.dp, shadow = 4.dp).padding(5.dp)) {
        options.forEach { (value, label) ->
            val isSel = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .clickable(role = Role.Tab) { onSelect(value) }
                    .then(if (isSel) Modifier.background(accent, RoundedCornerShape(5.dp)).border(2.5.dp, Brutal.Ink, RoundedCornerShape(5.dp)) else Modifier)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = BrutalType.Label) }
        }
    }
}

/** Gamepad button as a circle (face buttons) or rounded square (shoulders, D-pad). */
@Composable
fun ButtonGlyph(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    accent: Color = Brutal.Orange,
    round: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val shape = if (round) CircleShape else RoundedCornerShape(10.dp)
    val shadow = if (selected) 4.dp else 0.dp
    Box(
        modifier
            .size(size + shadow)
            .padding(end = shadow, bottom = shadow)
            .drawBehind {
                if (shadow > 0.dp) {
                    val s = shadow.toPx()
                    if (round) drawCircle(Brutal.Ink, radius = this.size.minDimension / 2, center = Offset(center.x + s, center.y + s))
                    else drawRoundRect(Brutal.Ink, topLeft = Offset(s, s), size = this.size, cornerRadius = CornerRadius(10.dp.toPx()))
                }
            }
            .then(if (onClick != null) Modifier.clickable(null, BrutalIndication(if (round) size / 2 else 10.dp), role = Role.RadioButton, onClick = onClick) else Modifier)
            .background(if (selected) accent else Brutal.Card, shape)
            .border(3.dp, Brutal.Ink, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = BrutalType.Heading.copy(fontSize = if (label.length > 5) 11.sp else if (label.length > 2) 14.sp else (size.value * 0.36f).sp))
    }
}

/** Radio row with a square-ish brutal radio. */
@Composable
fun BrutalRadio(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit, accent: Color, modifier: Modifier = Modifier) {
    Row(
        modifier
            .defaultMinSize(minHeight = 52.dp)
            .brutalBorder(if (selected) accent else Brutal.Card, radius = 8.dp, shadow = if (selected) 4.dp else 0.dp, border = 2.5.dp)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(22.dp).background(Brutal.Card, CircleShape).border(2.5.dp, Brutal.Ink, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (selected) Box(Modifier.size(10.dp).background(Brutal.Ink, CircleShape)) }
        androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        Column {
            Text(title, style = BrutalType.Label)
            if (subtitle != null) Text(subtitle, style = BrutalType.Small)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), style = BrutalType.Small.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp), modifier = modifier)

@Composable
fun RowScope.Grow() = androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

@Suppress("unused") private val unusedDark = darkColorScheme()
