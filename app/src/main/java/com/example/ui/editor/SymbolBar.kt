package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdeColors

data class QuickSymbolKey(
    val label: String,
    val insertText: String,
    val tag: String,
    val isAccent: Boolean = false
)

@Composable
fun SymbolBar(
    tabSize: Int,
    onInsertSymbol: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ideColors = LocalIdeColors.current
    val keys = listOf(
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
        QuickSymbolKey("+", "+", "symbol_plus"),
        QuickSymbolKey("-", "-", "symbol_minus"),
        QuickSymbolKey("*", "*", "symbol_star"),
        QuickSymbolKey("/", "/", "symbol_slash"),
        QuickSymbolKey("_", "_", "symbol_underscore"),
        QuickSymbolKey("#", "#", "symbol_hash"),
        QuickSymbolKey("!", "!", "symbol_bang"),
        QuickSymbolKey("<", "<", "symbol_lt"),
        QuickSymbolKey(">", ">", "symbol_gt")
    )

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(vertical = 5.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(keys, key = { it.tag }) { key ->
                Surface(
                    onClick = { onInsertSymbol(key.insertText) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (key.isAccent) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    } else {
                        ideColors.symbolKeyBackground
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (key.isAccent) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        }
                    ),
                    modifier = Modifier
                        .height(44.dp)
                        .widthIn(min = if (key.label == "Tab") 56.dp else 44.dp)
                        .testTag(key.tag)
                ) {
                    androidx.compose.foundation.layout.Box(
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = key.label,
                            fontFamily = CodeFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (key.label == "Tab") 13.sp else 16.sp,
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
