package com.example.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Grouped Undo/Redo history stack for mobile code editing.
 * Coalesces continuous word typing within [groupWindowMs] into a single undo step,
 * and flushes immediately on whitespace, newlines, large edits, pastes, or explicit actions.
 */
class EditorUndoRedoManager(
    private val maxEntries: Int = 120,
    private val groupWindowMs: Long = 650L
) {
    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()

    private var lastEditTimestampMs: Long = 0L
    private var lastEditKind: EditKind = EditKind.NONE
    private var lastKnownValue: TextFieldValue? = null

    private enum class EditKind {
        NONE,
        INSERT_WORD,
        DELETE,
        OTHER
    }

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    fun reset(initialValue: TextFieldValue) {
        undoStack.clear()
        redoStack.clear()
        lastEditTimestampMs = 0L
        lastEditKind = EditKind.NONE
        lastKnownValue = initialValue
    }

    /**
     * Records a transition from [previous] to [next].
     * Set [forceNewGroup] to true for format, paste, snippet insert, cut, or auto-import actions.
     */
    fun recordChange(
        previous: TextFieldValue,
        next: TextFieldValue,
        forceNewGroup: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (previous.text == next.text) {
            lastKnownValue = next
            return
        }

        val deltaLen = next.text.length - previous.text.length
        val kind = classifyEdit(previous, next, deltaLen, forceNewGroup)
        val withinWindow = (nowMs - lastEditTimestampMs) in 0..groupWindowMs

        val shouldCoalesce = !forceNewGroup &&
            undoStack.isNotEmpty() &&
            withinWindow &&
            kind == lastEditKind &&
            (kind == EditKind.INSERT_WORD || kind == EditKind.DELETE)

        if (!shouldCoalesce) {
            pushUndo(previous)
        }

        redoStack.clear()
        lastEditTimestampMs = nowMs
        lastEditKind = kind
        lastKnownValue = next
    }

    fun undo(current: TextFieldValue): TextFieldValue? {
        if (undoStack.isEmpty()) return null
        val previous = clampSelection(undoStack.removeLast())
        pushRedo(clampSelection(current))
        lastEditKind = EditKind.NONE
        lastEditTimestampMs = 0L
        lastKnownValue = previous
        return previous
    }

    fun redo(current: TextFieldValue): TextFieldValue? {
        if (redoStack.isEmpty()) return null
        val next = clampSelection(redoStack.removeLast())
        pushUndo(clampSelection(current))
        lastEditKind = EditKind.NONE
        lastEditTimestampMs = 0L
        lastKnownValue = next
        return next
    }

    private fun clampSelection(value: TextFieldValue): TextFieldValue {
        val len = value.text.length
        val start = value.selection.start.coerceIn(0, len)
        val end = value.selection.end.coerceIn(0, len)
        return if (start == value.selection.start && end == value.selection.end) {
            value
        } else {
            value.copy(selection = TextRange(start, end))
        }
    }

    private fun classifyEdit(
        previous: TextFieldValue,
        next: TextFieldValue,
        deltaLen: Int,
        forceNewGroup: Boolean
    ): EditKind {
        if (forceNewGroup) return EditKind.OTHER
        if (deltaLen == 1 && next.selection.collapsed) {
            val pos = (next.selection.start - 1).coerceIn(0, next.text.lastIndex.coerceAtLeast(0))
            val ch = next.text.getOrNull(pos)
            if (ch != null && (ch.isLetterOrDigit() || ch == '_')) {
                return EditKind.INSERT_WORD
            }
            return EditKind.OTHER
        }
        if (deltaLen == -1 && previous.selection.collapsed && next.selection.collapsed) {
            return EditKind.DELETE
        }
        return EditKind.OTHER
    }

    private fun pushUndo(value: TextFieldValue) {
        if (undoStack.lastOrNull()?.text == value.text) return
        undoStack.addLast(value)
        while (undoStack.size > maxEntries) {
            undoStack.removeFirst()
        }
    }

    private fun pushRedo(value: TextFieldValue) {
        if (redoStack.lastOrNull()?.text == value.text) return
        redoStack.addLast(value)
        while (redoStack.size > maxEntries) {
            redoStack.removeFirst()
        }
    }
}
