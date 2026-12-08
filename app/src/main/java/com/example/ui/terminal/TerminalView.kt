package com.example.ui.terminal

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Terminal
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.RuntimeStatus
import com.example.model.TerminalEntry
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors

@Composable
fun TerminalView(
    entries: List<TerminalEntry>,
    runtimeStatus: RuntimeStatus,
    pendingInputPrompt: String?,
    lastExecutionMs: Long?,
    lastRunSuccess: Boolean?,
    isOverlayMode: Boolean,
    fontSizeSp: Int,
    onBackToEditor: () -> Unit,
    onClear: () -> Unit,
    onRunAgain: () -> Unit,
    onStopResetRuntime: () -> Unit,
    onSubmitInput: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ideColors = LocalIdeColors.current
    val listState = rememberLazyListState()
    val isRunning = runtimeStatus == RuntimeStatus.RUNNING || runtimeStatus == RuntimeStatus.WAITING_INPUT

    LaunchedEffect(entries.size, pendingInputPrompt) {
        if (entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ideColors.terminalBackground)
            .then(if (isOverlayMode) Modifier.statusBarsPadding() else Modifier)
            .imePadding()
            .then(if (isOverlayMode) Modifier.navigationBarsPadding() else Modifier)
    ) {
        // Terminal Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isOverlayMode) {
                    TextButton(
                        onClick = onBackToEditor,
                        modifier = Modifier.testTag("terminal_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back_to_editor),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.action_back_editor),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = ideColors.cyanAccent,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.terminal_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Execution time / live status pill
                if (isRunning) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 2.dp,
                                color = ideColors.runAmber
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (pendingInputPrompt != null) "Input" else "Running",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                } else if (lastExecutionMs != null) {
                    val ok = lastRunSuccess != false
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (ok) {
                            ideColors.readyGreen.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    ) {
                        Text(
                            text = "${lastExecutionMs} ms",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (ok) ideColors.readyGreen else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (isOverlayMode && !isRunning) {
                    IconButton(
                        onClick = onRunAgain,
                        modifier = Modifier.testTag("terminal_rerun_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_run_code),
                            tint = ideColors.runAmber
                        )
                    }
                }

                // Stop / Reset Runtime button
                IconButton(
                    onClick = onStopResetRuntime,
                    modifier = Modifier.testTag("stop_reset_runtime_button")
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.StopCircle else Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.cd_stop_runtime),
                        tint = if (isRunning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Clear Terminal button
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("clear_terminal_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_terminal),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

        // Output Stream Area
        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = ideColors.cyanAccent,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.terminal_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.terminal_empty_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            SelectionContainer(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("terminal_output_list"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        when (entry) {
                            is TerminalEntry.Command -> {
                                Text(
                                    text = "${entry.prompt}${entry.command}",
                                    fontFamily = CodeFontFamily,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.48f).sp,
                                    color = ideColors.runAmber
                                )
                            }

                            is TerminalEntry.Stdout -> {
                                Text(
                                    text = entry.text,
                                    fontFamily = CodeFontFamily,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.48f).sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }

                            is TerminalEntry.Stderr -> {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = entry.text.trimEnd(),
                                        fontFamily = CodeFontFamily,
                                        fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                        lineHeight = (fontSizeSp * 1.44f).sp,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            is TerminalEntry.SystemNotice -> {
                                Text(
                                    text = entry.text,
                                    fontFamily = CodeFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (entry.isError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        ideColors.cyanAccent
                                    }
                                )
                            }

                            is TerminalEntry.ChartImage -> {
                                InlineMatplotlibCard(base64Png = entry.base64Png)
                            }
                        }
                    }
                }
            }
        }

        // Inline Interactive input() Bar
        AnimatedVisibility(
            visible = pendingInputPrompt != null,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            InteractiveInputBar(
                prompt = pendingInputPrompt.orEmpty(),
                onSubmit = onSubmitInput
            )
        }
    }
}

@Composable
private fun InlineMatplotlibCard(base64Png: String) {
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
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("matplotlib_chart_card")
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Text(
                    text = "Matplotlib Figure",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                )
                Image(
                    bitmap = bitmap,
                    contentDescription = stringResource(R.string.cd_chart_output),
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                )
            }
        }
    }
}

@Composable
private fun InteractiveInputBar(
    prompt: String,
    onSubmit: (String) -> Unit
) {
    val ideColors = LocalIdeColors.current
    var inputValue by remember(prompt) { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(prompt) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    fun sendNow() {
        val toSend = inputValue
        inputValue = ""
        onSubmit(toSend)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = ideColors.runAmber.copy(alpha = 0.65f), thickness = 1.5.dp)
            if (prompt.isNotBlank()) {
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
                        text = prompt.trim(),
                        fontFamily = CodeFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputValue,
                    onValueChange = { inputValue = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.terminal_input_placeholder),
                            fontFamily = CodeFontFamily,
                            fontSize = 13.sp
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = CodeFontFamily,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendNow() }),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ideColors.runAmber,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        cursorColor = ideColors.runAmber
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("terminal_input_field")
                )

                FilledIconButton(
                    onClick = { sendNow() },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = ideColors.runAmber,
                        contentColor = ideColors.onRunAmber
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("terminal_input_send_button")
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
