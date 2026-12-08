package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EditorSettings
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors
import com.example.ui.theme.SyntaxColors

@Composable
fun CodeEditorView(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    settings: EditorSettings,
    modifier: Modifier = Modifier
) {
    val ideColors = LocalIdeColors.current
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val visualTransformation = remember { PythonVisualTransformation() }

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val lineCount = remember(value.text) {
        value.text.count { it == '\n' } + 1
    }

    val activeLineIndex = remember(value.text, value.selection.start) {
        val cursor = value.selection.start.coerceIn(0, value.text.length)
        var line = 0
        for (i in 0 until cursor) {
            if (value.text[i] == '\n') line++
        }
        line
    }

    val fontSizeSp = settings.fontSizeSp.sp
    val lineHeightSp = (settings.fontSizeSp * 1.52f).sp
    val gutterWidth = remember(lineCount, settings.fontSizeSp) {
        val digits = lineCount.toString().length.coerceAtLeast(2)
        (digits * (settings.fontSizeSp * 0.72f) + 20f).dp
    }

    val editorTextStyle = remember(settings.fontSizeSp) {
        TextStyle(
            fontFamily = CodeFontFamily,
            fontSize = fontSizeSp,
            lineHeight = lineHeightSp,
            color = SyntaxColors.Default
        )
    }

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ideColors.editorBackground)
    ) {
        val minEditorWidth = (maxWidth - gutterWidth).coerceAtLeast(200.dp)

        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(verticalScrollState)
        ) {
            // Synchronized Line Number Gutter
            Box(
                modifier = Modifier
                    .width(gutterWidth)
                    .fillMaxHeight()
                    .background(ideColors.gutterBackground)
                    .drawBehind {
                        drawLine(
                            color = outlineColor,
                            start = Offset(size.width, 0f),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    .padding(top = 12.dp, bottom = 120.dp)
            ) {
                val layout = textLayoutResult
                val lineStarts = remember(value.text) {
                    buildList {
                        add(0)
                        for (idx in value.text.indices) {
                            if (value.text[idx] == '\n') add(idx + 1)
                        }
                    }
                }

                // Render each line number positioned at its exact visual baseline (even with word wrap)
                lineStarts.forEachIndexed { lineIdx, charOffset ->
                    val topOffsetDp = if (layout != null && charOffset <= layout.layoutInput.text.length) {
                        val visualLine = layout.getLineForOffset(charOffset)
                        with(density) { layout.getLineTop(visualLine).toDp() }
                    } else {
                        with(density) { (lineIdx * lineHeightSp.toPx()).toDp() }
                    }

                    val isActive = lineIdx == activeLineIndex
                    Text(
                        text = (lineIdx + 1).toString(),
                        style = TextStyle(
                            fontFamily = CodeFontFamily,
                            fontSize = (settings.fontSizeSp - 1).coerceAtLeast(10).sp,
                            lineHeight = lineHeightSp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.End
                        ),
                        color = if (isActive) ideColors.runAmber else mutedColor,
                        modifier = Modifier
                            .width(gutterWidth)
                            .padding(top = topOffsetDp, end = 10.dp, start = 4.dp)
                    )
                }
            }

            // Code Input Canvas
            val horizontalModifier = if (settings.wordWrap) {
                Modifier.weight(1f)
            } else {
                Modifier
                    .weight(1f)
                    .horizontalScroll(horizontalScrollState)
            }

            Box(
                modifier = horizontalModifier
                    .padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 120.dp),
                contentAlignment = Alignment.TopStart
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = { incoming ->
                        val processed = SmartAutoPairEngine.processImeChange(
                            previous = value,
                            current = incoming,
                            tabSize = settings.tabSize,
                            autoCloseEnabled = settings.autoClosePairs
                        )
                        onValueChange(processed)
                    },
                    textStyle = editorTextStyle,
                    cursorBrush = SolidColor(ideColors.runAmber),
                    visualTransformation = visualTransformation,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii
                    ),
                    onTextLayout = { result ->
                        textLayoutResult = result
                    },
                    modifier = Modifier
                        .widthIn(min = minEditorWidth)
                        .testTag("python_code_editor")
                )
            }
        }
    }
}
