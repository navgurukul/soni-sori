package org.merakilearn.ui.neugo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import org.merakilearn.R

/**
 * The Ella look (word-power-android `ui/Theme.kt`) in NeuGo Academy's colours.
 *
 * From Ella: one light look, Baloo 2 for headings and numbers, Synonym for everything
 * the interface says, our own buttons and cards, one main action per screen.
 * Colours: NavGurukul's (navgurukul.org) pink, purple, blush and ink.
 * Change the colours here and every NeuGo screen follows.
 */
object NeuGo {
    // Colours from navgurukul.org's palette. NeuGo's own site uses the same pink.
    /** Primary actions and the thing to look at. */
    val brand = Color(0xFFD81B60)
    val brandDeep = Color(0xFFAD1457)
    /** The pale pink ground behind a hero or a quiet card. */
    val blush = Color(0xFFFCE4EC)
    /** The second colour: a second kind of action, or a second subject. */
    val purple = Color(0xFF5E35B1)
    val purpleWash = Color(0xFFE6DDF7)
    val purpleDeep = Color(0xFF452A8C)
    val brandLight = Color(0xFFE84B83)
    val brandPale = Color(0xFFF3A0BE)
    val line = Color(0xFFE4DAF2)
    /** Done and correct. */
    val green = Color(0xFF43A047)
    /** Text and dark surfaces. */
    val ink = Color(0xFF1A1A1A)
    /** The app's ground. */
    val bg = Color(0xFFF5F0FC)
    val white = Color(0xFFFFFFFF)

    fun inkA(a: Float) = ink.copy(alpha = a)

    /** Secondary text: ink at 62%, as Ella's quiet labels are. */
    val muted = inkA(0.62f)
    /** A card's hairline edge. */
    val hairline = inkA(0.08f)
    /** A pill's or a field's edge. */
    val edge = inkA(0.12f)
}

/** Page gutter, card radius and the like, from Ella's screens. */
object Dims {
    val gutter = 22.dp
    val cardRadius = 24.dp
    val pill = 54.dp
}

@Immutable
class NeuGoFonts(val display: FontFamily, val body: FontFamily)

val LocalFonts = staticCompositionLocalOf { NeuGoFonts(FontFamily.Default, FontFamily.Default) }

private val Trim = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** Baloo 2: headings and numbers. */
@Composable
fun display(size: TextUnit, weight: FontWeight = FontWeight.ExtraBold, color: Color = NeuGo.ink, lineHeight: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = LocalFonts.current.display, fontSize = size, fontWeight = weight, color = color, lineHeight = lineHeight, lineHeightStyle = Trim)

/** Synonym: labels, buttons, prose. */
@Composable
fun sans(size: TextUnit, weight: FontWeight = FontWeight.Medium, color: Color = NeuGo.ink, lineHeight: TextUnit = TextUnit.Unspecified) =
    TextStyle(fontFamily = LocalFonts.current.body, fontSize = size, fontWeight = weight, color = color, lineHeight = lineHeight, lineHeightStyle = Trim)

@Composable
fun NeuGoTheme(content: @Composable () -> Unit) {
    val fonts = remember {
        NeuGoFonts(
            display = FontFamily(
                Font(R.font.baloo2_bold, FontWeight.Bold),
                Font(R.font.baloo2_extrabold, FontWeight.ExtraBold),
            ),
            body = FontFamily(
                Font(R.font.synonym_regular, FontWeight.Normal),
                Font(R.font.synonym_medium, FontWeight.Medium),
                Font(R.font.synonym_semibold, FontWeight.SemiBold),
                Font(R.font.synonym_bold, FontWeight.Bold),
            ),
        )
    }
    CompositionLocalProvider(LocalFonts provides fonts, content = content)
}
