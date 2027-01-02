package org.merakilearn.ui.neugo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Ella's building blocks (word-power-android `ui/Components.kt`), only the ones NeuGo screens use so far.

/** Text in one of the theme's styles. */
@Composable
fun Txt(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, align: TextAlign? = null) =
    BasicText(text, modifier, style.merge(TextStyle(color = color, textAlign = align ?: TextAlign.Unspecified)))

/** A small tracked-out label, upper case, as Ella's "TODAY'S PRACTICE" is. */
@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = NeuGo.muted) {
    // Hindi has no capitals, and its letters are too small to read at the size the English label uses.
    val latin = text.none { it in '\u0900'..'\u097F' }
    Txt(
        text.uppercase(),
        if (latin) TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
        else sans(13.sp, FontWeight.Bold),
        modifier, color = color,
    )
}

/** A screen's title, Baloo 2. */
@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: Int = 30) =
    Txt(text, display(size.sp, lineHeight = (size * 1.1).sp), modifier)

/** Quiet secondary text under a title. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, color: Color = NeuGo.muted, size: Float = 15f, align: TextAlign? = null) =
    Txt(text, sans(size.sp, lineHeight = (size * 1.4f).sp), modifier, color = color, align = align)

/** Ella's press feedback: the control sinks 2 points. No ripple. */
@Composable
fun Modifier.press(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    return this
        .graphicsLayer { translationY = if (down && enabled) 2.dp.toPx() else 0f }
        .clickable(src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

/** A small filled pill that says what tapping the card does. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, bg: Color = NeuGo.brand, fg: Color = NeuGo.white) {
    Box(
        modifier.clip(CircleShape).background(bg).padding(horizontal = 18.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(text, sans(14.sp, FontWeight.Bold), color = fg) }
}

/** A plain underlined text link, for a quiet second choice. */
@Composable
fun TextLink(text: String, modifier: Modifier = Modifier, color: Color = NeuGo.muted, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 44.dp).press(onClick = onClick), contentAlignment = Alignment.Center) {
        Txt(text, sans(14.sp, FontWeight.SemiBold).copy(textDecoration = TextDecoration.Underline), color = color)
    }
}

/** A card: radius 24, a hairline edge on white, no shadow. */
@Composable
fun Card(
    modifier: Modifier = Modifier, color: Color = NeuGo.white, padding: Dp = 20.dp,
    edge: Boolean = color == NeuGo.white, gap: Dp = 8.dp, content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Dims.cardRadius)
    Column(
        modifier.clip(shape).background(color).then(if (edge) Modifier.border(1.5.dp, NeuGo.hairline, shape) else Modifier).padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap), content = content,
    )
}

/** One of our line icons, tinted. */
@Composable
fun Icon(id: Int, tint: Color, size: Dp, modifier: Modifier = Modifier) =
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(id), contentDescription = null,
        modifier = modifier.then(Modifier.size(size)), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint),
    )

/** A round white button with one icon: back, profile. */
@Composable
fun RoundButton(icon: Int, label: String, tag: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).testTag(tag).semantics { contentDescription = label }.press(onClick = onClick)
            .clip(CircleShape).background(NeuGo.white).border(1.5.dp, NeuGo.line, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, NeuGo.ink, 22.dp) }
}

/**
 * The top of an inner screen: back, then the screen's name, then [end] if the screen has something to
 * put there. On a narrow phone, or with large text, the name beside [end] would be squeezed into a few
 * letters a line, so there [end] goes on its own line under the name.
 */
@Composable
fun TopBar(title: String, backLabel: String, onBack: () -> Unit, end: (@Composable () -> Unit)? = null) {
    val name: @Composable (Modifier) -> Unit = { Txt(title, display(26.sp, lineHeight = 29.sp), it) }
    val back: @Composable () -> Unit = { RoundButton(org.merakilearn.R.drawable.ic_neugo_back, backLabel, "back", onBack) }
    if (end == null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            back()
            name(Modifier.weight(1f))
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tight = maxWidth / LocalDensity.current.fontScale < TopBarRoomy
        if (tight) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                back()
                name(Modifier.weight(1f))
            }
            Box(Modifier.align(Alignment.End)) { end() }
        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            back()
            name(Modifier.weight(1f))
            end()
        }
    }
}

/** The width, at normal text size, from which a top bar has room for its name and something at its end on one line. */
private val TopBarRoomy = 340.dp

/** The one main action of a screen: a full-width pill with a darker lip under it, as Ella's is. */
@Composable
fun MainButton(
    text: String, tag: String, modifier: Modifier = Modifier, icon: Int? = null,
    bg: Color = NeuGo.brand, lip: Color = NeuGo.brandDeep, fg: Color = NeuGo.white, onClick: () -> Unit,
) {
    Box(modifier.fillMaxWidth().testTag(tag).press(onClick = onClick).clip(CircleShape).background(lip).padding(bottom = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Dims.pill).clip(CircleShape).background(bg).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, fg, 20.dp)
                Spacer(Modifier.width(8.dp))
            }
            Txt(text, display(18.sp), color = fg)
        }
    }
}

/** A thin progress bar. `part` is 0 to 1. */
@Composable
fun ProgressBar(part: Float, modifier: Modifier = Modifier, track: Color = NeuGo.line, fill: Color = NeuGo.brand) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxWidth(part.coerceIn(0f, 1f)).height(8.dp).clip(CircleShape).background(fill))
    }
}

/** The four-point sparkle from NeuGo's logo, as decoration. */
@Composable
fun Sparkle(size: Dp, color: Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.size(size)) {
        val w = this.size.width
        val c = w / 2
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(c, 0f)
            quadraticBezierTo(c, c, w, c)
            quadraticBezierTo(c, c, c, w)
            quadraticBezierTo(c, c, 0f, c)
            quadraticBezierTo(c, c, c, 0f)
            close()
        }
        drawPath(path, color)
    }
}
