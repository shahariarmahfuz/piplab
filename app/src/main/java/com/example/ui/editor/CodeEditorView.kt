package com.example.ui.editor

import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EditorSettings
import com.example.model.SyntaxDiagnostic
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun CodeEditorView(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    settings: EditorSettings,
    syntaxDiagnostic: SyntaxDiagnostic? = null,
    jumpToLineRequest: Pair<Int, Long>? = null,
    isFindBarVisible: Boolean = false,
    onCloseFindBar: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ideColors = LocalIdeColors.current
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val errorColor = MaterialTheme.colorScheme.error
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val verticalScrollState = rememberScrollState()
    val horizontalScrollState = rememberScrollState()
    val editorFocusRequester = remember { FocusRequester() }
    val density = LocalDensity.current

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    var showErrorHintBanner by remember { mutableStateOf(false) }
    var highlightedJumpLine by remember { mutableStateOf<Int?>(null) }
    var isInternalEdit by remember { mutableStateOf(false) }

    // Dismiss error hint automatically if syntax error is fixed
    LaunchedEffect(syntaxDiagnostic) {
        if (syntaxDiagnostic == null) {
            showErrorHintBanner = false
        }
    }

    val lineStarts = remember(value.text) {
        buildList {
            add(0)
            for (idx in value.text.indices) {
                if (value.text[idx] == '\n') add(idx + 1)
            }
        }
    }
    val lineCount = lineStarts.size

    val activeLineIndex = remember(value.text, value.selection.start) {
        val cursor = value.selection.start.coerceIn(0, value.text.length)
        var line = 0
        for (i in 0 until cursor) {
            if (value.text[i] == '\n') line++
        }
        line
    }

    // Subtle VS Code-style offending token range (null on blank lines, suppressed incomplete blocks, or toggle OFF)
    val errorTokenRange = remember(
        value.text,
        syntaxDiagnostic,
        activeLineIndex,
        settings.liveSyntaxErrors
    ) {
        PythonSyntaxHighlighter.resolveErrorTokenRange(
            code = value.text,
            diagnostic = syntaxDiagnostic,
            activeLineIndex0 = activeLineIndex,
            enabled = settings.liveSyntaxErrors
        )
    }
    val effectiveDiagnostic = if (errorTokenRange != null) syntaxDiagnostic else null

    LaunchedEffect(effectiveDiagnostic) {
        if (effectiveDiagnostic == null) {
            showErrorHintBanner = false
        }
    }

    val fontSizeSp = settings.fontSizeSp.sp
    val lineHeightSp = (settings.fontSizeSp * 1.42f).sp
    val lineHeightPx = with(density) { lineHeightSp.toPx() }.coerceAtLeast(1f)

    val gutterWidth = remember(lineCount, settings.fontSizeSp) {
        val digits = lineCount.toString().length.coerceAtLeast(2)
        (digits * (settings.fontSizeSp * 0.68f) + 24f).dp
    }

    val editorTextStyle = remember(settings.fontSizeSp, ideColors.syntax.defaultText) {
        TextStyle(
            fontFamily = CodeFontFamily,
            fontSize = fontSizeSp,
            lineHeight = lineHeightSp,
            color = ideColors.syntax.defaultText
        )
    }

    // Handle Jump-to-Line from Smart Error Doctor or Code Outline
    LaunchedEffect(jumpToLineRequest) {
        val req = jumpToLineRequest ?: return@LaunchedEffect
        val targetLine1Based = req.first.coerceIn(1, lineStarts.size.coerceAtLeast(1))
        val lineIdx = targetLine1Based - 1
        val charOffset = lineStarts.getOrElse(lineIdx) { 0 }.coerceIn(0, value.text.length)
        isInternalEdit = true
        try {
            onValueChange(value.copy(selection = TextRange(charOffset), composition = null))
        } finally {
            isInternalEdit = false
        }
        highlightedJumpLine = targetLine1Based
        val targetScrollPx = ((lineIdx - 3).coerceAtLeast(0) * lineHeightPx).toInt()
        verticalScrollState.animateScrollTo(targetScrollPx)
        try {
            editorFocusRequester.requestFocus()
        } catch (_: Exception) {
        }
        delay(1800L)
        if (highlightedJumpLine == targetLine1Based) {
            highlightedJumpLine = null
        }
    }

    // Inline Find state
    var findQuery by remember { mutableStateOf("") }
    var currentMatchIdx by remember { mutableIntStateOf(0) }
    val findMatches = remember(value.text, findQuery, isFindBarVisible) {
        if (!isFindBarVisible || findQuery.isEmpty()) {
            emptyList()
        } else {
            val matches = mutableListOf<IntRange>()
            val haystack = value.text.lowercase()
            val needle = findQuery.lowercase()
            var pos = haystack.indexOf(needle, 0)
            while (pos >= 0 && matches.size < 300) {
                matches.add(pos until (pos + needle.length))
                pos = haystack.indexOf(needle, pos + needle.length.coerceAtLeast(1))
            }
            matches
        }
    }

    fun selectFindMatch(index: Int) {
        if (findMatches.isEmpty()) return
        val safeIdx = ((index % findMatches.size) + findMatches.size) % findMatches.size
        currentMatchIdx = safeIdx
        val range = findMatches[safeIdx]
        val len = value.text.length
        val selStart = range.first.coerceIn(0, len)
        val selEnd = (range.last + 1).coerceIn(selStart, len)
        isInternalEdit = true
        try {
            onValueChange(value.copy(selection = TextRange(selStart, selEnd), composition = null))
        } finally {
            isInternalEdit = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ideColors.editorBackground)
    ) {
        // Compact Find Bar (only when Find is active)
        AnimatedVisibility(visible = isFindBarVisible) {
            Column {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_find_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BasicTextField(
                            value = findQuery,
                            onValueChange = {
                                findQuery = it
                                currentMatchIdx = 0
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = CodeFontFamily,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            decorationBox = { inner ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ideColors.editorBackground,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (findQuery.isEmpty()) {
                                            Text(
                                                text = "Find in file...",
                                                fontFamily = CodeFontFamily,
                                                fontSize = 13.sp,
                                                color = mutedColor
                                            )
                                        }
                                        inner()
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("editor_find_input")
                        )

                        Text(
                            text = if (findMatches.isEmpty()) "0/0" else "${currentMatchIdx.coerceIn(0, findMatches.lastIndex) + 1}/${findMatches.size}",
                            fontFamily = CodeFontFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        IconButton(
                            onClick = { selectFindMatch(currentMatchIdx - 1) },
                            enabled = findMatches.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match", modifier = Modifier.size(20.dp))
                        }

                        IconButton(
                            onClick = { selectFindMatch(currentMatchIdx + 1) },
                            enabled = findMatches.isNotEmpty(),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match", modifier = Modifier.size(20.dp))
                        }

                        IconButton(
                            onClick = onCloseFindBar,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close find bar", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                HorizontalDivider(color = outlineColor, thickness = 1.dp)
            }
        }

        // Concise 1-line dismissible syntax error hint when user taps error indicator
        AnimatedVisibility(visible = showErrorHintBanner && effectiveDiagnostic != null) {
            effectiveDiagnostic?.let { diag ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("syntax_error_hint_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Line ${diag.line}: ${diag.errorType} — ${diag.message}",
                            fontFamily = CodeFontFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showErrorHintBanner = false },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss syntax hint",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val minEditorWidth = (maxWidth - gutterWidth).coerceAtLeast(200.dp)
            val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(400f)

            // Visible viewport line window (with +/- 25 line buffer for smooth scroll without full-file tokenization)
            val visibleLineWindow by remember(lineStarts, lineHeightPx, viewportHeightPx) {
                derivedStateOf {
                    val scrollPx = verticalScrollState.value.toFloat()
                    val firstVisible = ((scrollPx / lineHeightPx).toInt() - 25).coerceAtLeast(0)
                    val visibleCount = (viewportHeightPx / lineHeightPx).toInt() + 50
                    val lastVisible = (firstVisible + visibleCount).coerceAtMost((lineStarts.size - 1).coerceAtLeast(0))
                    firstVisible..lastVisible
                }
            }

            // Debounced (130ms on edits) background viewport-only syntax highlighting
            var cachedHighlighted by remember { mutableStateOf<AnnotatedString?>(null) }
            var lastHighlightedText by remember { mutableStateOf("") }

            LaunchedEffect(
                value.text,
                ideColors.syntax,
                visibleLineWindow
            ) {
                val isTextEdit = value.text != lastHighlightedText
                if (isTextEdit && value.text.length > 160) {
                    delay(130L)
                }
                val startChar = lineStarts.getOrElse(visibleLineWindow.first) { 0 }.coerceIn(0, value.text.length)
                val endChar = if (visibleLineWindow.last + 1 < lineStarts.size) {
                    lineStarts[visibleLineWindow.last + 1].coerceIn(startChar, value.text.length)
                } else {
                    value.text.length
                }
                val highlighted = withContext(Dispatchers.Default) {
                    runCatching {
                        PythonSyntaxHighlighter.highlight(
                            code = value.text,
                            palette = ideColors.syntax,
                            viewportCharRange = startChar..endChar
                        )
                    }.getOrElse { err ->
                        Log.w("PyCraftEditor", "Syntax highlight fallback triggered", err)
                        AnnotatedString(value.text)
                    }
                }
                cachedHighlighted = highlighted
                lastHighlightedText = value.text
            }

            val visualTransformation = remember(cachedHighlighted) {
                CachedPythonVisualTransformation { cachedHighlighted }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScrollState)
            ) {
                // Synchronized Line Number Gutter with syntax error indicator dots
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
                        .padding(top = 12.dp, bottom = 140.dp)
                ) {
                    val layout = textLayoutResult

                    lineStarts.forEachIndexed { lineIdx, charOffset ->
                        val lineNum = lineIdx + 1
                        val topOffsetDp = if (layout != null &&
                            layout.lineCount > 0 &&
                            charOffset in 0..layout.layoutInput.text.length
                        ) {
                            runCatching {
                                val visualLine = layout.getLineForOffset(charOffset)
                                    .coerceIn(0, layout.lineCount - 1)
                                with(density) { layout.getLineTop(visualLine).toDp() }
                            }.getOrElse {
                                with(density) { (lineIdx * lineHeightPx).toDp() }
                            }
                        } else {
                            with(density) { (lineIdx * lineHeightPx).toDp() }
                        }

                        val isActive = lineIdx == activeLineIndex
                        val isErrorLine = effectiveDiagnostic?.line == lineNum

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier
                                .width(gutterWidth)
                                .padding(top = topOffsetDp, end = 8.dp, start = 4.dp)
                                .then(
                                    if (isErrorLine) {
                                        Modifier.clickable { showErrorHintBanner = !showErrorHintBanner }
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            if (isErrorLine) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(errorColor.copy(alpha = 0.85f))
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            Text(
                                text = lineNum.toString(),
                                style = TextStyle(
                                    fontFamily = CodeFontFamily,
                                    fontSize = (settings.fontSizeSp - 1).coerceAtLeast(10).sp,
                                    lineHeight = lineHeightSp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.End
                                ),
                                color = when {
                                    isErrorLine -> errorColor.copy(alpha = 0.9f)
                                    isActive -> MaterialTheme.colorScheme.primary
                                    else -> mutedColor
                                }
                            )
                        }
                    }
                }

                // Code Input Canvas with generous 140dp bottom padding so last lines never sit behind toolbars/IME
                val horizontalModifier = if (settings.wordWrap) {
                    Modifier.weight(1f)
                } else {
                    Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScrollState)
                }

                Box(
                    modifier = horizontalModifier
                        .drawBehind {
                            val layout = textLayoutResult ?: return@drawBehind
                            val topPadPx = 12.dp.toPx()

                            fun drawLineHighlight(lineIdx0: Int, color: androidx.compose.ui.graphics.Color) {
                                if (layout.lineCount <= 0) return
                                val offset = lineStarts.getOrNull(lineIdx0) ?: return
                                if (offset !in 0..layout.layoutInput.text.length) return
                                runCatching {
                                    val visualLine = layout.getLineForOffset(offset)
                                        .coerceIn(0, layout.lineCount - 1)
                                    val top = layout.getLineTop(visualLine) + topPadPx
                                    val bottom = layout.getLineBottom(visualLine) + topPadPx
                                    drawRect(
                                        color = color,
                                        topLeft = Offset(0f, top),
                                        size = Size(size.width, (bottom - top).coerceAtLeast(1f))
                                    )
                                }
                            }

                            drawLineHighlight(activeLineIndex, ideColors.activeLineHighlight)
                            highlightedJumpLine?.let { jumpLine ->
                                drawLineHighlight(jumpLine - 1, ideColors.jumpLineHighlight)
                            }
                        }
                        .drawWithContent {
                            drawContent()
                            // Subtle VS Code-style wavy red underline directly under the offending token only
                            val tokenRange = errorTokenRange ?: return@drawWithContent
                            val layout = textLayoutResult ?: return@drawWithContent
                            val layoutLen = layout.layoutInput.text.length
                            if (layout.lineCount <= 0 || tokenRange.first < 0 || tokenRange.last >= layoutLen) {
                                return@drawWithContent
                            }
                            runCatching {
                                val leftPadPx = 12.dp.toPx()
                                val topPadPx = 12.dp.toPx()
                                val startBox = layout.getBoundingBox(tokenRange.first)
                                val endBox = layout.getBoundingBox(tokenRange.last)
                                val startX = startBox.left + leftPadPx
                                val endX = (if (endBox.top == startBox.top) endBox.right else startBox.right) + leftPadPx
                                val minWidthPx = 6.dp.toPx()
                                val finalEndX = maxOf(endX, startX + minWidthPx)
                                val baseY = startBox.bottom + topPadPx - 1.5.dp.toPx()

                                val waveStep = 3.dp.toPx()
                                val waveAmp = 1.2.dp.toPx()
                                val path = Path()
                                var x = startX
                                var up = true
                                path.moveTo(x, baseY)
                                while (x < finalEndX) {
                                    val nextX = (x + waveStep).coerceAtMost(finalEndX)
                                    val y = if (up) baseY - waveAmp else baseY + waveAmp
                                    path.lineTo(nextX, y)
                                    x = nextX
                                    up = !up
                                }
                                drawPath(
                                    path = path,
                                    color = errorColor.copy(alpha = 0.85f),
                                    style = Stroke(
                                        width = 1.25.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                        .padding(start = 12.dp, end = 24.dp, top = 12.dp, bottom = 140.dp),
                    contentAlignment = Alignment.TopStart
                ) {
                    BasicTextField(
                        value = value,
                        onValueChange = { incoming ->
                            if (isInternalEdit) return@BasicTextField
                            isInternalEdit = true
                            try {
                                val processed = try {
                                    SmartAutoPairEngine.processImeChange(
                                        previous = value,
                                        current = incoming,
                                        tabSize = settings.tabSize,
                                        autoCloseEnabled = settings.autoClosePairs
                                    )
                                } catch (e: Exception) {
                                    Log.w("PyCraftEditor", "IME helper fallback triggered", e)
                                    incoming
                                }
                                val len = processed.text.length
                                val safeSelection = TextRange(
                                    processed.selection.start.coerceIn(0, len),
                                    processed.selection.end.coerceIn(0, len)
                                )
                                onValueChange(
                                    if (safeSelection == processed.selection) processed
                                    else processed.copy(selection = safeSelection)
                                )
                            } finally {
                                isInternalEdit = false
                            }
                        },
                        textStyle = editorTextStyle,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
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
                            .focusRequester(editorFocusRequester)
                            .testTag("python_code_editor")
                    )
                }
            }
        }
    }
}
