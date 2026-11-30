package com.racepocket.app.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import java.util.Locale
import androidx.compose.material3.LocalTextStyle as M3TextStyle
import androidx.compose.material3.Text as M3Text

/** Settings › "Texto em caixa alta". When on, every text in the app is shown in upper case. */
val LocalUppercase = staticCompositionLocalOf { true }

@Composable
fun upText(s: String): String = if (LocalUppercase.current) s.uppercase(Locale.getDefault()) else s

/** Drop-in replacement for Material's Text that follows the upper-case setting. */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = M3TextStyle.current
) {
    M3Text(
        text = upText(text), modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
        fontWeight = fontWeight, fontFamily = fontFamily, letterSpacing = letterSpacing, textDecoration = textDecoration,
        textAlign = textAlign, lineHeight = lineHeight, overflow = overflow, softWrap = softWrap,
        maxLines = maxLines, minLines = minLines, onTextLayout = onTextLayout, style = style
    )
}

@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = M3TextStyle.current
) {
    M3Text(text = text, modifier = modifier, color = color, fontSize = fontSize, fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines, style = style)
}

/**
 * One-line text that keeps [fontSize] when it fits and otherwise steps down (0.5sp at a time,
 * not below [minSize]) until the whole text fits the width it was given.
 */
@Composable
fun FitText(
    text: String,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    minSize: TextUnit = (fontSize.value * 0.7f).sp
) {
    val shown = upText(text)
    val measurer = rememberTextMeasurer()
    val base = M3TextStyle.current.copy(fontWeight = fontWeight)
    BoxWithConstraints(modifier) {
        val maxPx = constraints.maxWidth
        val size = remember(shown, maxPx, fontSize, base) {
            var s = fontSize.value
            while (s > minSize.value &&
                measurer.measure(shown, base.copy(fontSize = s.sp), maxLines = 1, softWrap = false).size.width > maxPx
            ) s -= 0.5f
            s.sp
        }
        M3Text(shown, color = color, fontSize = size, fontWeight = fontWeight, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}
