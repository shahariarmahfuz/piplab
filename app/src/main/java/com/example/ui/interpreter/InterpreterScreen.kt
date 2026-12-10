package com.example.ui.interpreter

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.engine.RuntimeStatus
import com.example.model.TerminalEntry
import com.example.ui.editor.SmartIndentHelper
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors
import kotlinx.coroutines.delay

@Composable
fun InterpreterScreen(
    entries: List<TerminalEntry>,
    runtimeStatus: RuntimeStatus,
    needsMoreInput: Boolean,
    isEvaluating: Boolean,
    pendingInputPrompt: String?,
    history: List<String>,
    fontSizeSp: Int,
    onBack: () -> Unit,
    onSubmitLine: (String) -> Unit,
    onSubmitInput: (String) -> Unit,
    onClearOutput: () -> Unit,
    onResetSession: () -> Unit
) {
    BackHandler(onBack = onBack)

    val ideColors = LocalIdeColors.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var inputField by remember { mutableStateOf(TextFieldValue("")) }
    var historyCursor by remember { mutableIntStateOf(-1) }
    var draftBeforeHistory by remember { mutableStateOf("") }
    var cursorVisible by remember { mutableStateOf(true) }
    val isWaitingForInput = pendingInputPrompt != null

    LaunchedEffect(isWaitingForInput, lifecycleOwner) {
        if (!isWaitingForInput) {
            cursorVisible = false
            return@LaunchedEffect
        }
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            cursorVisible = true
            while (true) {
                delay(530L)
                cursorVisible = !cursorVisible
            }
        }
    }

    val lastEntrySignature = entries.lastOrNull()
    LaunchedEffect(entries.size, lastEntrySignature, pendingInputPrompt, inputField.text, imeBottomPx) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.scrollToItem(total - 1)
        }
    }

    LaunchedEffect(needsMoreInput) {
        if (needsMoreInput && inputField.text.isEmpty()) {
            inputField = TextFieldValue("    ", selection = TextRange(4))
        }
    }

    fun executeSend() {
        val text = inputField.text
        inputField = TextFieldValue("")
        historyCursor = -1
        draftBeforeHistory = ""
        if (pendingInputPrompt != null) {
            onSubmitInput(text)
        } else {
            onSubmitLine(text)
        }
    }

    fun navigateHistory(up: Boolean) {
        if (history.isEmpty()) return
        if (up) {
            if (historyCursor == -1) {
                draftBeforeHistory = inputField.text
                historyCursor = history.lastIndex
            } else if (historyCursor > 0) {
                historyCursor--
            }
            val cmd = history[historyCursor]
            inputField = TextFieldValue(cmd, selection = TextRange(cmd.length))
        } else {
            if (historyCursor == -1) return
            if (historyCursor < history.lastIndex) {
                historyCursor++
                val cmd = history[historyCursor]
                inputField = TextFieldValue(cmd, selection = TextRange(cmd.length))
            } else {
                historyCursor = -1
                inputField = TextFieldValue(draftBeforeHistory, selection = TextRange(draftBeforeHistory.length))
            }
        }
    }

    val lastIsStdout = entries.lastOrNull() is TerminalEntry.Stdout

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ideColors.terminalBackground)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
    ) {
        // Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("repl_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_to_editor)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.repl_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            runtimeStatus == RuntimeStatus.LOADING -> "Loading Python 3.12..."
                            isWaitingForInput -> "Waiting for input()"
                            isEvaluating -> "Evaluating..."
                            needsMoreInput -> "Multi-line block (blank Enter to run)"
                            else -> "Persistent REPL session"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (needsMoreInput || isWaitingForInput) ideColors.runAmber else ideColors.readyGreen
                    )
                }

                if (isEvaluating || runtimeStatus == RuntimeStatus.LOADING) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                        color = ideColors.runAmber
                    )
                }

                IconButton(
                    onClick = onClearOutput,
                    modifier = Modifier.testTag("repl_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_terminal),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onResetSession,
                    modifier = Modifier.testTag("repl_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.cd_repl_reset),
                        tint = ideColors.runAmber
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

        // REPL Console Output Stream
        SelectionContainer(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("repl_output_list"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(entries, key = { _, item -> item.id }) { index, entry ->
                    val isLast = index == entries.lastIndex
                    when (entry) {
                        is TerminalEntry.Command -> {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            color = if (entry.prompt.startsWith("...")) ideColors.cyanAccent else ideColors.runAmber,
                                            fontWeight = FontWeight.Bold
                                        )
                                    ) {
                                        append(entry.prompt)
                                    }
                                    withStyle(SpanStyle(color = ideColors.terminalLiveText)) {
                                        append(entry.command)
                                    }
                                },
                                fontFamily = CodeFontFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.44f).sp
                            )
                        }

                        is TerminalEntry.Stdout -> {
                            if (isLast && isWaitingForInput) {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = ideColors.readyGreen)) {
                                            append(entry.text)
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = ideColors.terminalLiveText,
                                                fontWeight = FontWeight.Medium
                                            )
                                        ) {
                                            append(inputField.text)
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = if (cursorVisible) ideColors.runAmber else Color.Transparent,
                                                fontWeight = FontWeight.Bold
                                            )
                                        ) {
                                            append("▏")
                                        }
                                    },
                                    fontFamily = CodeFontFamily,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.44f).sp
                                )
                            } else {
                                Text(
                                    text = entry.text.trimEnd('\n'),
                                    fontFamily = CodeFontFamily,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.44f).sp,
                                    color = ideColors.readyGreen
                                )
                            }
                        }

                        is TerminalEntry.Stderr -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = entry.text.trimEnd(),
                                    fontFamily = CodeFontFamily,
                                    fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                    lineHeight = (fontSizeSp * 1.42f).sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        is TerminalEntry.SystemNotice -> {
                            Text(
                                text = entry.text,
                                fontFamily = CodeFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = if (entry.isError) MaterialTheme.colorScheme.error else ideColors.cyanAccent
                            )
                        }

                        is TerminalEntry.ChartImage -> {
                            ReplInlineChartCard(base64Png = entry.base64Png)
                        }
                    }
                }

                if (isWaitingForInput && !lastIsStdout) {
                    item(key = "repl_live_fallback_echo") {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = ideColors.cyanAccent, fontWeight = FontWeight.Bold)) {
                                    append("> ")
                                }
                                withStyle(SpanStyle(color = ideColors.terminalLiveText, fontWeight = FontWeight.Medium)) {
                                    append(inputField.text)
                                }
                                withStyle(
                                    SpanStyle(
                                        color = if (cursorVisible) ideColors.runAmber else Color.Transparent,
                                        fontWeight = FontWeight.Bold
                                    )
                                ) {
                                    append("▏")
                                }
                            },
                            fontFamily = CodeFontFamily,
                            fontSize = fontSizeSp.sp,
                            lineHeight = (fontSizeSp * 1.44f).sp
                        )
                    }
                }

                item(key = "repl_bottom_anchor") {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }

        // Bottom Mobile-Friendly High-Contrast REPL Control + Input Bar (Light & Dark cohesive)
        Surface(
            color = ideColors.terminalInputBarBackground,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    color = if (isWaitingForInput || needsMoreInput) {
                        ideColors.runAmber.copy(alpha = 0.75f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    thickness = 1.dp
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { navigateHistory(up = true) },
                        shape = RoundedCornerShape(8.dp),
                        color = ideColors.symbolKeyBackground,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("repl_history_up")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.cd_history_up),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { navigateHistory(up = false) },
                        shape = RoundedCornerShape(8.dp),
                        color = ideColors.symbolKeyBackground,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("repl_history_down")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.cd_history_down),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            inputField = SmartIndentHelper.insertAtCursor(inputField, "    ")
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("repl_tab_button")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                            Text(
                                text = "Tab",
                                fontFamily = CodeFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (pendingInputPrompt != null) {
                        Text(
                            text = "INPUT › ${pendingInputPrompt.trim()}",
                            fontFamily = CodeFontFamily,
                            fontSize = 11.sp,
                            color = ideColors.runAmber,
                            maxLines = 1
                        )
                    } else if (needsMoreInput) {
                        Surface(
                            onClick = {
                                inputField = TextFieldValue("")
                                onSubmitLine("")
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = ideColors.playGreen.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ideColors.playGreen.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("repl_run_block_button")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = "Run Block",
                                    fontFamily = CodeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = ideColors.playGreen
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val promptLabel = when {
                        isWaitingForInput -> ">"
                        needsMoreInput -> "..."
                        else -> ">>>"
                    }
                    Text(
                        text = promptLabel,
                        fontFamily = CodeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = if (needsMoreInput || isWaitingForInput) ideColors.cyanAccent else ideColors.runAmber,
                        modifier = Modifier.padding(start = 2.dp)
                    )

                    OutlinedTextField(
                        value = inputField,
                        onValueChange = { inputField = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = if (isWaitingForInput) {
                                    stringResource(R.string.terminal_input_placeholder)
                                } else {
                                    stringResource(R.string.repl_input_hint)
                                },
                                fontFamily = CodeFontFamily,
                                fontSize = 13.sp,
                                color = ideColors.terminalPlaceholderText
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = CodeFontFamily,
                            fontSize = 15.sp,
                            color = ideColors.terminalLiveText
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Send
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = { executeSend() },
                            onDone = { executeSend() }
                        ),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = ideColors.terminalLiveText,
                            unfocusedTextColor = ideColors.terminalLiveText,
                            focusedContainerColor = ideColors.terminalInputFieldBackground,
                            unfocusedContainerColor = ideColors.terminalInputFieldBackground,
                            focusedBorderColor = ideColors.runAmber,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            cursorColor = ideColors.runAmber
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("repl_input_field")
                    )

                    FilledIconButton(
                        onClick = { executeSend() },
                        enabled = !isEvaluating || isWaitingForInput,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = ideColors.playGreen,
                            contentColor = ideColors.onPlayGreen
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("repl_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_input)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplInlineChartCard(base64Png: String) {
    val bitmap = remember(base64Png) {
        try {
            val bytes = Base64.decode(base64Png, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
    if (bitmap != null) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.cd_chart_output),
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
        }
    }
}
