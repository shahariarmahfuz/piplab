package com.example.ui.terminal

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.R
import com.example.engine.RuntimeStatus
import com.example.model.ErrorDiagnosis
import com.example.model.TerminalEntry
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors
import kotlinx.coroutines.delay

@Composable
fun TerminalView(
    entries: List<TerminalEntry>,
    runtimeStatus: RuntimeStatus,
    pendingInputPrompt: String?,
    lastExecutionMs: Long?,
    lastRunSuccess: Boolean?,
    errorDiagnosis: ErrorDiagnosis? = null,
    installingPackage: String? = null,
    isOverlayMode: Boolean,
    fontSizeSp: Int,
    onBackToEditor: () -> Unit,
    onClear: () -> Unit,
    onRunAgain: () -> Unit,
    onStopExecution: () -> Unit,
    onResetRuntime: () -> Unit,
    onSubmitInput: (String) -> Unit,
    onJumpToLine: (Int) -> Unit = {},
    onInstallMissingPackage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ideColors = LocalIdeColors.current
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isRunning = runtimeStatus == RuntimeStatus.RUNNING || runtimeStatus == RuntimeStatus.WAITING_INPUT
    val isWaitingForInput = pendingInputPrompt != null

    // Hoisted live input state mirrored both in the sticky input bar and inline after the prompt
    var liveInputText by remember(pendingInputPrompt) { mutableStateOf("") }
    var cursorVisible by remember { mutableStateOf(true) }

    // Lifecycle-aware cursor blink: automatically pauses when app is backgrounded (0 background CPU)
    LaunchedEffect(isWaitingForInput, lifecycleOwner) {
        if (!isWaitingForInput) {
            liveInputText = ""
            cursorVisible = false
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            cursorVisible = true
            while (true) {
                delay(530L)
                cursorVisible = !cursorVisible
            }
        }
    }

    // Auto-scroll to bottom anchor on new output, input() start, keyboard open, and every keystroke
    val lastEntrySignature = entries.lastOrNull()
    LaunchedEffect(entries.size, lastEntrySignature, pendingInputPrompt, liveInputText, imeBottomPx, errorDiagnosis) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.scrollToItem(total - 1)
        }
    }

    val lastIsStdout = entries.lastOrNull() is TerminalEntry.Stdout

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ideColors.terminalBackground)
            .then(if (isOverlayMode) Modifier.statusBarsPadding() else Modifier)
            .then(
                if (isOverlayMode) {
                    Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                } else {
                    Modifier
                }
            )
    ) {
        // Minimal Material 3 Terminal Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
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
                                text = if (isWaitingForInput) "Input" else "Running",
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
                            ideColors.playGreen.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    ) {
                        Text(
                            text = "${lastExecutionMs} ms",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (ok) ideColors.playGreen else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Primary Run / Instant Stop button
                if (isRunning) {
                    FilledIconButton(
                        onClick = onStopExecution,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = ideColors.stopRed,
                            contentColor = ideColors.onStopRed
                        ),
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("terminal_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = stringResource(R.string.cd_stop_runtime),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = onRunAgain,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = ideColors.playGreen,
                            contentColor = ideColors.onPlayGreen
                        ),
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("terminal_rerun_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_run_code),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(
                    onClick = onResetRuntime,
                    modifier = Modifier.testTag("stop_reset_runtime_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.cd_reset_runtime),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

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
        if (entries.isEmpty() && !isWaitingForInput) {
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
                    itemsIndexed(entries, key = { _, item -> item.id }) { index, entry ->
                        val isLast = index == entries.lastIndex
                        when (entry) {
                            is TerminalEntry.Command -> {
                                Text(
                                    text = "${entry.prompt}${entry.command}",
                                    fontFamily = CodeFontFamily,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.44f).sp,
                                    color = ideColors.runAmber
                                )
                            }

                            is TerminalEntry.Stdout -> {
                                if (isLast && isWaitingForInput) {
                                    Text(
                                        text = buildAnnotatedString {
                                            withStyle(SpanStyle(color = ideColors.terminalLiveText)) {
                                                append(entry.text)
                                            }
                                            withStyle(
                                                SpanStyle(
                                                    color = ideColors.terminalLiveText,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            ) {
                                                append(liveInputText)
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
                                        lineHeight = (fontSizeSp * 1.44f).sp,
                                        modifier = Modifier.testTag("terminal_live_inline_echo")
                                    )
                                } else {
                                    Text(
                                        text = entry.text,
                                        fontFamily = CodeFontFamily,
                                        fontSize = fontSizeSp.sp,
                                        lineHeight = (fontSizeSp * 1.44f).sp,
                                        color = ideColors.terminalLiveText
                                    )
                                }
                            }

                            is TerminalEntry.Stderr -> {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = entry.text.trimEnd(),
                                        fontFamily = CodeFontFamily,
                                        fontSize = (fontSizeSp - 1).coerceAtLeast(11).sp,
                                        lineHeight = (fontSizeSp * 1.42f).sp,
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

                    // Fallback inline echo when input() has an empty prompt
                    if (isWaitingForInput && !lastIsStdout) {
                        item(key = "terminal_live_fallback_echo") {
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            color = ideColors.cyanAccent,
                                            fontWeight = FontWeight.Bold
                                        )
                                    ) {
                                        append("> ")
                                    }
                                    withStyle(
                                        SpanStyle(
                                            color = ideColors.terminalLiveText,
                                            fontWeight = FontWeight.Medium
                                        )
                                    ) {
                                        append(liveInputText)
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
                                lineHeight = (fontSizeSp * 1.44f).sp,
                                modifier = Modifier.testTag("terminal_live_inline_echo")
                            )
                        }
                    }

                    // Bottom anchor guarantees multi-line stdout scrolls all the way to the last line
                    item(key = "terminal_bottom_anchor") {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }

        // Collapsible Smart Error Doctor Card (100% offline, shown on script failure)
        if (!isRunning && errorDiagnosis != null) {
            SmartErrorDoctorCard(
                diagnosis = errorDiagnosis,
                isInstallingPackage = installingPackage != null,
                installingPackageName = installingPackage,
                onJumpToLine = onJumpToLine,
                onInstallMissingPackage = onInstallMissingPackage,
                onReRun = onRunAgain
            )
        }

        // Always-Visible High-Contrast Sticky Input Bar directly above the Android soft keyboard
        if (isWaitingForInput) {
            InteractiveInputBar(
                prompt = pendingInputPrompt.orEmpty(),
                inputValue = liveInputText,
                onInputValueChange = { liveInputText = it },
                onSubmit = {
                    val toSend = liveInputText
                    liveInputText = ""
                    onSubmitInput(toSend)
                }
            )
        }
    }
}

@Composable
private fun SmartErrorDoctorCard(
    diagnosis: ErrorDiagnosis,
    isInstallingPackage: Boolean,
    installingPackageName: String?,
    onJumpToLine: (Int) -> Unit,
    onInstallMissingPackage: (String) -> Unit,
    onReRun: () -> Unit
) {
    val ideColors = LocalIdeColors.current
    var expanded by remember(diagnosis) { mutableStateOf(true) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("smart_error_doctor_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.55f),
                thickness = 1.dp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoFixHigh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.error_doctor_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = diagnosis.errorType,
                        fontFamily = CodeFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                    contentDescription = "Toggle error doctor",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = diagnosis.friendlyExplanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (diagnosis.failingLine != null) {
                            OutlinedButton(
                                onClick = { onJumpToLine(diagnosis.failingLine) },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("error_doctor_jump_line")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Jump to Line ${diagnosis.failingLine}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        if (diagnosis.installablePackage != null) {
                            val pkg = diagnosis.installablePackage
                            val installingThis = isInstallingPackage && installingPackageName.equals(pkg, ignoreCase = true)
                            Button(
                                onClick = { onInstallMissingPackage(pkg) },
                                enabled = !isInstallingPackage,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ideColors.playGreen,
                                    contentColor = ideColors.onPlayGreen
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("error_doctor_install_pkg")
                            ) {
                                if (installingThis) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = ideColors.onPlayGreen
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Installing...", style = MaterialTheme.typography.labelLarge)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Install $pkg", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        } else {
                            TextButton(
                                onClick = onReRun,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = ideColors.playGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Re-Run", color = ideColors.playGreen)
                            }
                        }
                    }
                }
            }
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
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
    inputValue: String,
    onInputValueChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val ideColors = LocalIdeColors.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(prompt) {
        delay(60L)
        try {
            focusRequester.requestFocus()
            keyboardController?.show()
        } catch (_: Exception) {
        }
    }

    Surface(
        color = ideColors.terminalInputBarBackground,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("terminal_sticky_input_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = ideColors.cyanAccent.copy(alpha = 0.75f),
                thickness = 1.5.dp
            )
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
                        color = ideColors.terminalLiveText.copy(alpha = 0.85f),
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
                Text(
                    text = ">",
                    fontFamily = CodeFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = ideColors.cyanAccent,
                    modifier = Modifier.padding(start = 4.dp)
                )

                OutlinedTextField(
                    value = inputValue,
                    onValueChange = onInputValueChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.terminal_input_placeholder),
                            fontFamily = CodeFontFamily,
                            fontSize = 14.sp,
                            color = ideColors.terminalPlaceholderText
                        )
                    },
                    singleLine = true,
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
                        onSend = { onSubmit() },
                        onDone = { onSubmit() }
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
                        .testTag("terminal_input_field")
                )

                FilledIconButton(
                    onClick = onSubmit,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = ideColors.playGreen,
                        contentColor = ideColors.onPlayGreen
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
