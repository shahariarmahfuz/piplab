package com.example.ui.shell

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.StopCircle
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.RuntimeStatus
import com.example.model.TerminalEntry
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors
import com.example.ui.theme.TerminalInputBarBg
import com.example.ui.theme.TerminalInputFieldBg
import com.example.ui.theme.TerminalLiveText
import kotlinx.coroutines.delay

private data class ShellQuickChip(
    val label: String,
    val tag: String,
    val action: String,
    val executeImmediately: Boolean = false
)

@Composable
fun WorkspaceShellScreen(
    entries: List<TerminalEntry>,
    cwd: String,
    runtimeStatus: RuntimeStatus,
    isRunning: Boolean,
    pendingInputPrompt: String?,
    history: List<String>,
    fontSizeSp: Int,
    onBack: () -> Unit,
    onSubmitCommand: (String) -> Unit,
    onSubmitInput: (String) -> Unit,
    onClearOutput: () -> Unit,
    onStopResetRuntime: () -> Unit
) {
    BackHandler(onBack = onBack)

    val ideColors = LocalIdeColors.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var inputField by remember { mutableStateOf(TextFieldValue("")) }
    var historyCursor by remember { mutableIntStateOf(-1) }
    var draftBeforeHistory by remember { mutableStateOf("") }
    var cursorVisible by remember { mutableStateOf(true) }
    val isWaitingForInput = pendingInputPrompt != null

    val quickChips = remember {
        listOf(
            ShellQuickChip("ls", "shell_chip_ls", "ls", executeImmediately = true),
            ShellQuickChip("python ", "shell_chip_python", "python "),
            ShellQuickChip("pip install ", "shell_chip_pip", "pip install "),
            ShellQuickChip("clear", "shell_chip_clear", "clear", executeImmediately = true),
            ShellQuickChip("↑", "shell_chip_up", "__UP__"),
            ShellQuickChip("↓", "shell_chip_down", "__DOWN__"),
            ShellQuickChip("help", "shell_chip_help", "help", executeImmediately = true),
            ShellQuickChip("pip list", "shell_chip_pip_list", "pip list", executeImmediately = true)
        )
    }

    LaunchedEffect(isWaitingForInput) {
        if (!isWaitingForInput) {
            cursorVisible = false
            return@LaunchedEffect
        }
        cursorVisible = true
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
        while (true) {
            delay(530L)
            cursorVisible = !cursorVisible
        }
    }

    val lastEntrySignature = entries.lastOrNull()
    LaunchedEffect(entries.size, lastEntrySignature, pendingInputPrompt, inputField.text, imeBottomPx) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.scrollToItem(total - 1)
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
            onSubmitCommand(text)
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
        // Top App Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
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
                    modifier = Modifier.testTag("shell_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_to_editor)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.shell_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isWaitingForInput) "Waiting for input()" else "pycraft:$cwd",
                        fontFamily = CodeFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isWaitingForInput) ideColors.runAmber else ideColors.cyanAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isRunning || runtimeStatus == RuntimeStatus.LOADING) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .size(18.dp),
                        strokeWidth = 2.dp,
                        color = ideColors.runAmber
                    )
                }

                IconButton(
                    onClick = onStopResetRuntime,
                    modifier = Modifier.testTag("shell_stop_reset_button")
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.StopCircle else Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.cd_stop_runtime),
                        tint = if (isRunning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onClearOutput,
                    modifier = Modifier.testTag("shell_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_terminal),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Shell Output Log
        SelectionContainer(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("shell_output_list"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(entries, key = { _, item -> item.id }) { index, entry ->
                    val isLast = index == entries.lastIndex
                    when (entry) {
                        is TerminalEntry.Command -> {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = ideColors.readyGreen, fontWeight = FontWeight.Bold)) {
                                        append(entry.prompt)
                                    }
                                    withStyle(SpanStyle(color = TerminalLiveText)) {
                                        append(entry.command)
                                    }
                                },
                                fontFamily = CodeFontFamily,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.45f).sp
                            )
                        }

                        is TerminalEntry.Stdout -> {
                            if (isLast && isWaitingForInput) {
                                Text(
                                    text = buildAnnotatedString {
                                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground)) {
                                            append(entry.text)
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = TerminalLiveText,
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
                                    lineHeight = (fontSizeSp * 1.45f).sp
                                )
                            } else {
                                Text(
                                    text = entry.text.trimEnd('\n'),
                                    fontFamily = CodeFontFamily,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.45f).sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }

                        is TerminalEntry.Stderr -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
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
                            ShellInlineChartCard(base64Png = entry.base64Png)
                        }
                    }
                }

                if (isWaitingForInput && !lastIsStdout) {
                    item(key = "shell_live_fallback_echo") {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = ideColors.cyanAccent, fontWeight = FontWeight.Bold)) {
                                    append("> ")
                                }
                                withStyle(SpanStyle(color = TerminalLiveText, fontWeight = FontWeight.Medium)) {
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
                            lineHeight = (fontSizeSp * 1.45f).sp
                        )
                    }
                }

                item(key = "shell_bottom_anchor") {
                    Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }

        // Bottom High-Contrast Quick-Action Chips + Command / Interactive Input Bar
        Surface(
            color = TerminalInputBarBg,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(
                    color = if (isWaitingForInput) {
                        ideColors.runAmber.copy(alpha = 0.75f)
                    } else {
                        ideColors.cyanAccent.copy(alpha = 0.45f)
                    },
                    thickness = 1.5.dp
                )

                if (pendingInputPrompt != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 14.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "INPUT › ",
                            fontFamily = CodeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = ideColors.runAmber
                        )
                        Text(
                            text = pendingInputPrompt.trim().ifEmpty { "Waiting for program input..." },
                            fontFamily = CodeFontFamily,
                            fontSize = 12.sp,
                            color = TerminalLiveText.copy(alpha = 0.85f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(quickChips, key = { it.tag }) { chip ->
                            Surface(
                                onClick = {
                                    when (chip.action) {
                                        "__UP__" -> navigateHistory(up = true)
                                        "__DOWN__" -> navigateHistory(up = false)
                                        else -> {
                                            if (chip.executeImmediately) {
                                                if (!isRunning) onSubmitCommand(chip.action)
                                            } else {
                                                inputField = TextFieldValue(
                                                    text = chip.action,
                                                    selection = TextRange(chip.action.length)
                                                )
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = ideColors.symbolKeyBackground,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .height(40.dp)
                                    .testTag(chip.tag)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = chip.label,
                                        fontFamily = CodeFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // High-Contrast Command / Input Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = if (isWaitingForInput) 6.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isWaitingForInput) ">" else "$",
                        fontFamily = CodeFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = if (isWaitingForInput) ideColors.cyanAccent else ideColors.readyGreen,
                        modifier = Modifier.padding(start = 4.dp)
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
                                    stringResource(R.string.shell_input_hint)
                                },
                                fontFamily = CodeFontFamily,
                                fontSize = 13.sp,
                                color = Color(0xFF9AA5B8)
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = CodeFontFamily,
                            fontSize = 15.sp,
                            color = TerminalLiveText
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
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TerminalLiveText,
                            unfocusedTextColor = TerminalLiveText,
                            focusedContainerColor = TerminalInputFieldBg,
                            unfocusedContainerColor = TerminalInputFieldBg,
                            focusedBorderColor = if (isWaitingForInput) ideColors.runAmber else ideColors.cyanAccent,
                            unfocusedBorderColor = ideColors.cyanAccent.copy(alpha = 0.5f),
                            cursorColor = ideColors.runAmber
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .testTag("shell_input_field")
                    )

                    FilledIconButton(
                        onClick = { executeSend() },
                        enabled = !isRunning || isWaitingForInput,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = ideColors.runAmber,
                            contentColor = ideColors.onRunAmber
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("shell_send_button")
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
private fun ShellInlineChartCard(base64Png: String) {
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
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
