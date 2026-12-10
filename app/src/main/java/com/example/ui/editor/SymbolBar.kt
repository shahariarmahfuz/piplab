package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.CompletionItem
import com.example.model.CompletionKind
import com.example.model.ImportHint
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors

data class QuickSymbolKey(
    val label: String,
    val insertText: String,
    val tag: String,
    val isAccent: Boolean = false
)

/**
 * Slim, Material 3 Quick Action Bar + Python Symbol Keys + non-blocking IntelliSense strip
 * + dismissible Auto-Import / Install hint chip, docked directly above the soft keyboard.
 */
@Composable
fun SymbolBar(
    tabSize: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    completions: List<CompletionItem>,
    importHints: List<ImportHint>,
    onInsertSymbol: (String) -> Unit,
    onSelectCompletion: (CompletionItem) -> Unit,
    onApplyImportHint: (ImportHint) -> Unit,
    onDismissImportHint: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onCut: () -> Unit,
    onToggleFind: () -> Unit,
    onFormatCode: () -> Unit,
    onOpenSnippets: () -> Unit,
    onOpenQuickDocs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ideColors = LocalIdeColors.current
    var showSymbolRow by remember { mutableStateOf(true) }

    val keys = remember(tabSize) {
        listOf(
            QuickSymbolKey("Tab", " ".repeat(tabSize), "symbol_tab", isAccent = true),
            QuickSymbolKey("(", "(", "symbol_lparen"),
            QuickSymbolKey(")", ")", "symbol_rparen"),
            QuickSymbolKey("[", "[", "symbol_lbracket"),
            QuickSymbolKey("]", "]", "symbol_rbracket"),
            QuickSymbolKey("{", "{", "symbol_lbrace"),
            QuickSymbolKey("}", "}", "symbol_rbrace"),
            QuickSymbolKey(":", ":", "symbol_colon", isAccent = true),
            QuickSymbolKey("\"", "\"", "symbol_dquote"),
            QuickSymbolKey("'", "'", "symbol_squote"),
            QuickSymbolKey("=", "=", "symbol_equals"),
            QuickSymbolKey("_", "_", "symbol_underscore"),
            QuickSymbolKey("#", "#", "symbol_hash"),
            QuickSymbolKey("+", "+", "symbol_plus"),
            QuickSymbolKey("-", "-", "symbol_minus"),
            QuickSymbolKey("*", "*", "symbol_star"),
            QuickSymbolKey("/", "/", "symbol_slash"),
            QuickSymbolKey("!", "!", "symbol_bang"),
            QuickSymbolKey("<", "<", "symbol_lt"),
            QuickSymbolKey(">", ">", "symbol_gt")
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Subtle, non-intrusive Auto-Import / Missing Package hint chip (dismissible)
            AnimatedVisibility(visible = importHints.isNotEmpty() && completions.isEmpty()) {
                val hint = importHints.firstOrNull()
                if (hint != null) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isStdlib = hint is ImportHint.AddStdlibImport
                            val chipLabel = when (hint) {
                                is ImportHint.AddStdlibImport -> "Add `import ${hint.moduleName}`"
                                is ImportHint.InstallThirdPartyPackage -> "Install `${hint.pipPackageName}` via pip"
                            }
                            Surface(
                                onClick = { onApplyImportHint(hint) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isStdlib) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .testTag("import_hint_chip_${hint.moduleName}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isStdlib) Icons.Rounded.AddCircleOutline else Icons.Rounded.Download,
                                        contentDescription = null,
                                        tint = if (isStdlib) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = chipLabel,
                                        fontFamily = CodeFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = if (isStdlib) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onDismissImportHint(hint.id) }
                                    .testTag("dismiss_import_hint")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss hint",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Non-blocking IntelliSense Autocomplete strip (appears above toolbar while typing)
            AnimatedVisibility(visible = completions.isNotEmpty()) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(vertical = 5.dp)
                            .testTag("intellisense_bar"),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(completions, key = { "${it.kind}_${it.label}" }) { item ->
                            val badgeText = when (item.kind) {
                                CompletionKind.KEYWORD -> "kw"
                                CompletionKind.BUILTIN -> "bi"
                                CompletionKind.FUNCTION -> "fn"
                                CompletionKind.CLASS -> "cls"
                                CompletionKind.VARIABLE -> "var"
                                CompletionKind.MODULE -> "mod"
                            }
                            val badgeColor = when (item.kind) {
                                CompletionKind.KEYWORD -> ideColors.syntax.keyword
                                CompletionKind.BUILTIN -> ideColors.syntax.builtin
                                CompletionKind.FUNCTION -> ideColors.syntax.function
                                CompletionKind.CLASS -> ideColors.syntax.decorator
                                CompletionKind.VARIABLE -> ideColors.syntax.number
                                CompletionKind.MODULE -> ideColors.cyanAccent
                            }

                            Surface(
                                onClick = { onSelectCompletion(item) },
                                shape = RoundedCornerShape(8.dp),
                                color = ideColors.symbolKeyBackground,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("completion_${item.label}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = badgeText,
                                        fontFamily = CodeFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = badgeColor
                                    )
                                    Text(
                                        text = item.label,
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
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)

            // 3. Slim Horizontally Scrollable Editor Quick Action Bar
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(vertical = 4.dp)
                    .testTag("editor_quick_action_bar"),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    QuickActionPill(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        label = "Undo",
                        contentDesc = stringResource(R.string.cd_undo),
                        enabled = canUndo,
                        tag = "action_undo",
                        onClick = onUndo
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.AutoMirrored.Rounded.Redo,
                        label = "Redo",
                        contentDesc = stringResource(R.string.cd_redo),
                        enabled = canRedo,
                        tag = "action_redo",
                        onClick = onRedo
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.Rounded.SelectAll,
                        label = "All",
                        contentDesc = stringResource(R.string.cd_select_all),
                        tag = "action_select_all",
                        onClick = onSelectAll
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.Rounded.ContentCopy,
                        label = "Copy",
                        contentDesc = stringResource(R.string.cd_copy),
                        tag = "action_copy",
                        onClick = onCopy
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.Rounded.ContentPaste,
                        label = "Paste",
                        contentDesc = stringResource(R.string.cd_paste),
                        tag = "action_paste",
                        onClick = onPaste
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.Rounded.ContentCut,
                        label = "Cut",
                        contentDesc = stringResource(R.string.cd_cut),
                        tag = "action_cut",
                        onClick = onCut
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.Rounded.Search,
                        label = "Find",
                        contentDesc = stringResource(R.string.cd_find),
                        tag = "action_find",
                        onClick = onToggleFind
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = "Format",
                        contentDesc = stringResource(R.string.cd_format_code),
                        tag = "action_format",
                        onClick = onFormatCode
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.Rounded.DataObject,
                        label = "Snippets",
                        contentDesc = stringResource(R.string.cd_snippets),
                        tag = "action_snippets",
                        onClick = onOpenSnippets
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        label = "Docs",
                        contentDesc = stringResource(R.string.cd_quick_docs),
                        tag = "action_quick_docs",
                        onClick = onOpenQuickDocs
                    )
                }
                item {
                    QuickActionPill(
                        icon = Icons.Rounded.Keyboard,
                        label = if (showSymbolRow) "Hide Keys" else "Keys",
                        contentDesc = "Toggle Python symbol keys",
                        isActive = showSymbolRow,
                        tag = "action_toggle_symbols",
                        onClick = { showSymbolRow = !showSymbolRow }
                    )
                }
            }

            // 4. Fast Python Symbol Keys Row (collapsible via toggle)
            AnimatedVisibility(visible = showSymbolRow) {
                Column {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        thickness = 1.dp
                    )
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(vertical = 4.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(keys, key = { it.tag }) { key ->
                            Surface(
                                onClick = { onInsertSymbol(key.insertText) },
                                shape = RoundedCornerShape(7.dp),
                                color = if (key.isAccent) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    ideColors.symbolKeyBackground
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (key.isAccent) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .height(36.dp)
                                    .widthIn(min = if (key.label == "Tab") 52.dp else 38.dp)
                                    .testTag(key.tag)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 9.dp)
                                ) {
                                    Text(
                                        text = key.label,
                                        fontFamily = CodeFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = if (key.label == "Tab") 12.sp else 15.sp,
                                        color = if (key.isAccent) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionPill(
    icon: ImageVector,
    label: String,
    contentDesc: String,
    tag: String,
    enabled: Boolean = true,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f)
        isActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = if (isActive) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (enabled) 0.7f else 0.3f)
        },
        modifier = Modifier
            .height(34.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
