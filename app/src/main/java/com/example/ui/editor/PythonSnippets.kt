package com.example.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.model.CodeSnippet

/**
 * Indent-aware Python code snippets for 1-tap mobile insertion.
 */
object PythonSnippets {

    val all: List<CodeSnippet> = listOf(
        CodeSnippet(
            id = "for_loop",
            title = "for loop",
            description = "Iterate over a range or collection",
            template = "for i in range(10):\n    print(i)"
        ),
        CodeSnippet(
            id = "while_loop",
            title = "while loop",
            description = "Repeat while condition holds",
            template = "count = 0\nwhile count < 5:\n    print(count)\n    count += 1"
        ),
        CodeSnippet(
            id = "def_function",
            title = "def function",
            description = "Define a reusable function with return",
            template = "def calculate(value):\n    result = value * 2\n    return result"
        ),
        CodeSnippet(
            id = "if_elif_else",
            title = "if / elif / else",
            description = "Multi-branch conditional logic",
            template = "if score >= 90:\n    print(\"A\")\nelif score >= 80:\n    print(\"B\")\nelse:\n    print(\"C\")"
        ),
        CodeSnippet(
            id = "try_except",
            title = "try / except",
            description = "Handle runtime errors gracefully",
            template = "try:\n    value = int(input(\"Enter a number: \"))\n    print(\"Valid:\", value)\nexcept ValueError as err:\n    print(\"Invalid input:\", err)"
        ),
        CodeSnippet(
            id = "list_comp",
            title = "list comprehension",
            description = "Build transformed lists in one line",
            template = "squares = [x ** 2 for x in range(1, 11) if x % 2 == 0]"
        ),
        CodeSnippet(
            id = "read_write_file",
            title = "read / write file",
            description = "Write and read a workspace text file",
            template = "with open(\"data.txt\", \"w\", encoding=\"utf-8\") as f:\n    f.write(\"Hello PyCraft!\\n\")\n\nwith open(\"data.txt\", \"r\", encoding=\"utf-8\") as f:\n    content = f.read()\n    print(content)"
        ),
        CodeSnippet(
            id = "input_int",
            title = "input + int",
            description = "Prompt user and parse an integer safely",
            template = "num = int(input(\"Enter a number: \"))"
        ),
        CodeSnippet(
            id = "class_template",
            title = "class definition",
            description = "Python class with __init__ and method",
            template = "class Item:\n    def __init__(self, name, price):\n        self.name = name\n        self.price = price\n\n    def summary(self):\n        return f\"{self.name}: ${'$'}{self.price:.2f}\""
        )
    )

    /**
     * Inserts [snippet] at the cursor position while automatically matching the current line's
     * indentation level for every subsequent line of the snippet.
     */
    fun insertWithIndent(
        current: TextFieldValue,
        snippet: CodeSnippet,
        tabSize: Int = 4
    ): TextFieldValue {
        val text = current.text
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(start, text.length)

        // Compute leading whitespace of the current line
        val lineStart = if (start == 0) 0 else {
            val nl = text.lastIndexOf('\n', startIndex = start - 1)
            if (nl < 0) 0 else nl + 1
        }
        val currentIndent = text.substring(lineStart, start).takeWhile { it == ' ' || it == '\t' }
        val indentUnit = " ".repeat(tabSize.coerceIn(2, 4))

        val snippetLines = snippet.template.split("\n").map { rawLine ->
            // Respect user's tabSize if 2 spaces
            if (tabSize == 2) {
                val leading = rawLine.takeWhile { it == ' ' }.length
                val reduced = " ".repeat(leading / 2)
                reduced + rawLine.drop(leading)
            } else {
                rawLine.replace("\t", indentUnit)
            }
        }

        val indentedSnippet = buildString {
            snippetLines.forEachIndexed { idx, line ->
                if (idx > 0) append('\n')
                if (idx == 0) {
                    append(line)
                } else if (line.isNotEmpty()) {
                    append(currentIndent)
                    append(line)
                }
            }
        }

        val updated = buildString(text.length - (end - start) + indentedSnippet.length) {
            append(text, 0, start)
            append(indentedSnippet)
            append(text, end, text.length)
        }
        val newCursor = start + indentedSnippet.length
        return TextFieldValue(
            text = updated,
            selection = TextRange(newCursor),
            composition = null
        )
    }
}
