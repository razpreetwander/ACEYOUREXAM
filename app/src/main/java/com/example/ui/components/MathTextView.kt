package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

private val MATH_PATTERN = Regex(
    """(\$\$.+?\$\$|\$[^$\n]+\$|\\\(.+?\\\)|\\\[.+?\\\]|\\frac\{|\\sqrt\{|\\sum|\\int|\\alpha|\\beta|\\theta|\\pi)""",
    setOf(RegexOption.DOT_MATCHES_ALL)
)

fun containsMathFormula(text: String): Boolean = MATH_PATTERN.containsMatchIn(text)

/**
 * Renders plain text natively with Compose Text (0ms overhead) and automatically
 * upgrades to KaTeX WebView rendering whenever LaTeX math delimiters/commands are present.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MathTextView(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF0F172A),
    fontSize: TextUnit = 17.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    lineHeight: TextUnit = 26.sp,
    fontFamily: FontFamily = FontFamily.Default
) {
    val hasMath = remember(text) { containsMathFormula(text) }

    if (!hasMath) {
        Text(
            text = text,
            modifier = modifier,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = fontSize,
                fontWeight = fontWeight,
                color = color,
                lineHeight = lineHeight
            )
        )
        return
    }

    val hexColor = remember(color) {
        String.format("#%06X", 0xFFFFFF and color.toArgb())
    }
    val fontSizePx = fontSize.value
    val escapedText = remember(text) {
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\n", "<br/>")
    }

    val html = remember(escapedText, hexColor, fontSizePx) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0"/>
          <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/katex@0.16.11/dist/katex.min.css">
          <script defer src="https://cdn.jsdelivr.net/npm/katex@0.16.11/dist/katex.min.js"></script>
          <script defer src="https://cdn.jsdelivr.net/npm/katex@0.16.11/dist/contrib/auto-render.min.js"
            onload="renderMathInElement(document.body, {delimiters: [
              {left: '$$', right: '$$', display: true},
              {left: '$', right: '$', display: false},
              {left: '\\\\(', right: '\\\\)', display: false},
              {left: '\\\\[', right: '\\\\]', display: true}
            ], throwOnError: false});"></script>
          <style>
            body {
              margin: 0;
              padding: 0;
              background: transparent;
              color: $hexColor;
              font-family: sans-serif;
              font-size: ${fontSizePx}px;
              font-weight: 600;
              line-height: 1.5;
              word-wrap: break-word;
            }
          </style>
        </head>
        <body>$escapedText</body>
        </html>
        """.trimIndent()
    }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentHeight(),
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = false
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL("https://cdn.jsdelivr.net", html, "text/html", "UTF-8", null)
        }
    )
}
