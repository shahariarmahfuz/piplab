package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.EditorSettings
import com.example.ui.editor.PythonSyntaxHighlighter
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors
import kotlin.math.roundToInt

@Composable
fun EditorSettingsDialog(
    settings: EditorSettings,
    onFontSizeChange: (Int) -> Unit,
    onTabSizeChange: (Int) -> Unit,
    onWordWrapChange: (Boolean) -> Unit,
    onAmoledBlackChange: (Boolean) -> Unit,
    onAutoClosePairsChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val ideColors = LocalIdeColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Font Size Slider (12–22)
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.settings_font_size),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${settings.fontSizeSp} px",
                            fontFamily = CodeFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = ideColors.runAmber
                        )
                    }
                    Slider(
                        value = settings.fontSizeSp.toFloat(),
                        onValueChange = { onFontSizeChange(it.roundToInt()) },
                        valueRange = 12f..22f,
                        steps = 9,
                        colors = SliderDefaults.colors(
                            thumbColor = ideColors.runAmber,
                            activeTrackColor = ideColors.runAmber
                        ),
                        modifier = Modifier.testTag("settings_font_size_slider")
                    )

                    // Live preview box
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ideColors.editorBackground,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = PythonSyntaxHighlighter.highlight("def greet(name):\n    print(f\"Hi {name}!\")"),
                            fontFamily = CodeFontFamily,
                            fontSize = settings.fontSizeSp.sp,
                            lineHeight = (settings.fontSizeSp * 1.45f).sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Tab Size (2 or 4 spaces)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.settings_tab_size),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.tabSize == 2,
                            onClick = { onTabSizeChange(2) },
                            label = { Text("2 spaces", fontFamily = CodeFontFamily) },
                            modifier = Modifier.testTag("settings_tab_2")
                        )
                        FilterChip(
                            selected = settings.tabSize == 4,
                            onClick = { onTabSizeChange(4) },
                            label = { Text("4 spaces", fontFamily = CodeFontFamily) },
                            modifier = Modifier.testTag("settings_tab_4")
                        )
                    }
                }

                // Word Wrap toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_word_wrap),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.settings_word_wrap_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.wordWrap,
                        onCheckedChange = onWordWrapChange,
                        modifier = Modifier.testTag("settings_word_wrap_switch")
                    )
                }

                // Dark / AMOLED Black Theme toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_amoled_theme),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.settings_amoled_theme_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.amoledBlack,
                        onCheckedChange = onAmoledBlackChange,
                        modifier = Modifier.testTag("settings_amoled_switch")
                    )
                }

                // Auto-close brackets & quotes toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = stringResource(R.string.settings_auto_close_pairs),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.settings_auto_close_pairs_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoClosePairs,
                        onCheckedChange = onAutoClosePairsChange,
                        modifier = Modifier.testTag("settings_auto_close_switch")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_done_button")
            ) {
                Text("Done")
            }
        }
    )
}
