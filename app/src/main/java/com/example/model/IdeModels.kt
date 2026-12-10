package com.example.model

import java.util.UUID

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class PyFile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val content: String,
    val lastModified: Long = System.currentTimeMillis()
)

data class EditorSettings(
    val fontSizeSp: Int = 14,
    val tabSize: Int = 4,
    val wordWrap: Boolean = false,
    val amoledBlack: Boolean = false,
    val autoClosePairs: Boolean = true,
    val liveSyntaxErrors: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK
)

enum class ActiveScreen {
    EDITOR,
    INTERPRETER,
    SHELL,
    PIP
}

data class InstalledPackage(
    val name: String,
    val version: String
)

data class QuickPackageInfo(
    val name: String,
    val summary: String,
    val category: String
)

data class SyntaxDiagnostic(
    val line: Int,
    val column: Int = 1,
    val message: String,
    val errorType: String = "SyntaxError"
)

data class ErrorDiagnosis(
    val errorType: String,
    val rawMessage: String,
    val friendlyExplanation: String,
    val failingLine: Int?,
    val failingFile: String?,
    val missingModule: String? = null,
    val installablePackage: String? = null
)

sealed interface ImportHint {
    val id: String
    val moduleName: String

    data class AddStdlibImport(
        override val moduleName: String
    ) : ImportHint {
        override val id: String = "add_import_$moduleName"
    }

    data class InstallThirdPartyPackage(
        override val moduleName: String,
        val pipPackageName: String
    ) : ImportHint {
        override val id: String = "install_pkg_$pipPackageName"
    }
}

enum class CompletionKind {
    KEYWORD,
    BUILTIN,
    FUNCTION,
    CLASS,
    VARIABLE,
    MODULE
}

data class CompletionItem(
    val label: String,
    val insertText: String,
    val kind: CompletionKind,
    val detail: String = "",
    val cursorBackOffset: Int = 0
)

enum class SymbolKind {
    CLASS,
    FUNCTION,
    METHOD
}

data class CodeSymbol(
    val name: String,
    val signature: String,
    val lineNumber: Int,
    val kind: SymbolKind,
    val indentLevel: Int = 0
)

data class QuickDocEntry(
    val symbol: String,
    val signature: String,
    val summary: String,
    val example: String,
    val category: String
)

data class CodeSnippet(
    val id: String,
    val title: String,
    val description: String,
    val template: String,
    val cursorMarker: String = ""
)

sealed interface TerminalEntry {
    val id: String

    data class Command(
        override val id: String = UUID.randomUUID().toString(),
        val prompt: String,
        val command: String
    ) : TerminalEntry

    data class Stdout(
        override val id: String = UUID.randomUUID().toString(),
        val text: String
    ) : TerminalEntry

    data class Stderr(
        override val id: String = UUID.randomUUID().toString(),
        val text: String
    ) : TerminalEntry

    data class SystemNotice(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        val isError: Boolean = false
    ) : TerminalEntry

    data class ChartImage(
        override val id: String = UUID.randomUUID().toString(),
        val base64Png: String
    ) : TerminalEntry
}

data class StarterTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val fileName: String,
    val code: String
)

object StarterTemplates {
    val all: List<StarterTemplate> = listOf(
        StarterTemplate(
            id = "hello_world",
            title = "Hello World",
            subtitle = "Python 3.12 greeting & interactive intro",
            fileName = "main.py",
            code = """
import sys

print("Welcome to PyCraft IDE!")
print(f"Running Python {sys.version.split()[0]} (WebAssembly)")
print("-" * 36)

name = input("What is your name? ")
print(f"\nHello, {name}! Ready to build with Python.")

squares = [n ** 2 for n in range(1, 6)]
print("First 5 squares:", squares)
""".trimIndent() + "\n"
        ),
        StarterTemplate(
            id = "shop_calculator",
            title = "Interactive Shop Calculator",
            subtitle = "Looping cart totals with tax & receipt",
            fileName = "shop_calculator.py",
            code = """
# Interactive Shop Calculator
TAX_RATE = 0.08
cart = []

print("=== PyCraft Shop Calculator ===")
print("Enter item names and prices. Type 'done' to checkout.\n")

while True:
    item = input("Item name (or 'done'): ").strip()
    if item.lower() == "done" or item == "":
        break
    try:
        price = float(input(f"Price for {item} ($): "))
        qty = int(input(f"Quantity of {item}: "))
        cart.append((item, price, qty))
        print(f"  + Added {qty}x {item} @ ${'$'}{price:.2f}\n")
    except ValueError:
        print("  ! Please enter valid numbers.\n")

print("\n--------- RECEIPT ---------")
subtotal = 0.0
for item, price, qty in cart:
    line_total = price * qty
    subtotal += line_total
    print(f"{item:<14} {qty}x ${'$'}{price:>6.2f} = ${'$'}{line_total:>7.2f}")

tax = subtotal * TAX_RATE
total = subtotal + tax
print("-" * 27)
print(f"Subtotal: ${'$'}{subtotal:.2f}")
print(f"Tax (8%): ${'$'}{tax:.2f}")
print(f"TOTAL:    ${'$'}{total:.2f}")
""".trimIndent() + "\n"
        ),
        StarterTemplate(
            id = "guessing_game",
            title = "Number Guessing Game",
            subtitle = "Random secret number with hints & attempts",
            fileName = "guessing_game.py",
            code = """
import random

secret = random.randint(1, 50)
attempts = 0

print("=== Number Guessing Game ===")
print("I'm thinking of a number between 1 and 50.\n")

while True:
    raw = input("Your guess: ").strip()
    if not raw.isdigit():
        print("Please type a whole number between 1 and 50.")
        continue

    guess = int(raw)
    attempts += 1

    if guess < secret:
        print("Too low! Try higher.\n")
    elif guess > secret:
        print("Too high! Try lower.\n")
    else:
        print(f"\nSpot on! {secret} was the secret number.")
        print(f"Solved in {attempts} attempt(s)!")
        break
""".trimIndent() + "\n"
        ),
        StarterTemplate(
            id = "dictionary_lookup",
            title = "Dictionary Lookup",
            subtitle = "Interactive Python glossary search",
            fileName = "dictionary_lookup.py",
            code = """
glossary = {
    "list": "An ordered, mutable collection defined with square brackets [].",
    "tuple": "An ordered, immutable sequence defined with parentheses ().",
    "dict": "Key-value hash map offering O(1) average lookup time {}.",
    "set": "An unordered collection of unique hashable elements.",
    "lambda": "An inline anonymous single-expression function.",
    "comprehension": "Concise syntax to construct lists, dicts, or sets in one expression.",
    "decorator": "A callable (@name) that wraps a function or class to extend behavior.",
}

print("=== Python Glossary Lookup ===")
print("Available terms:", ", ".join(sorted(glossary.keys())))
print("Type 'quit' to exit.\n")

while True:
    term = input("Lookup term: ").strip().lower()
    if term in ("quit", "exit", "q", ""):
        print("Goodbye!")
        break
    if term in glossary:
        print(f"  {term.upper()}: {glossary[term]}\n")
    else:
        matches = [k for k in glossary if term in k]
        if matches:
            print(f"  Not found. Did you mean: {', '.join(matches)}?\n")
        else:
            print(f"  No entry found for '{term}'.\n")
""".trimIndent() + "\n"
        ),
        StarterTemplate(
            id = "matplotlib_chart",
            title = "Matplotlib Sine Plot",
            subtitle = "Install matplotlib & numpy in Packages to render inline PNG",
            fileName = "sine_plot.py",
            code = """
# Tip: Install 'matplotlib' & 'numpy' from the Pip Packages drawer first!
import numpy as np
import matplotlib.pyplot as plt

x = np.linspace(0, 4 * np.pi, 300)
y1 = np.sin(x)
y2 = np.cos(x) * 0.65

plt.style.use("dark_background")
fig, ax = plt.subplots(figsize=(6, 3.6))
ax.plot(x, y1, color="#61AFEF", linewidth=2.2, label="sin(x)")
ax.plot(x, y2, color="#FFC107", linewidth=2.2, linestyle="--", label="0.65·cos(x)")
ax.set_title("PyCraft Wave Visualizer", color="#E6EDF3", pad=12)
ax.set_xlabel("Radians")
ax.set_ylabel("Amplitude")
ax.grid(alpha=0.2)
ax.legend()

plt.show()
print("Chart rendered inline!")
""".trimIndent() + "\n"
        )
    )

    val quickPackages: List<QuickPackageInfo> = listOf(
        QuickPackageInfo("numpy", "N-dimensional arrays & fast numerical computing", "Scientific"),
        QuickPackageInfo("matplotlib", "2D plotting & inline PNG charts via plt.show()", "Visualization"),
        QuickPackageInfo("pandas", "DataFrames, CSV analysis & tabular data tools", "Data Science"),
        QuickPackageInfo("sympy", "Symbolic mathematics, algebra & calculus", "Math"),
        QuickPackageInfo("scipy", "Signal processing, optimization & statistics", "Scientific"),
        QuickPackageInfo("micropip", "Pyodide WebAssembly package installer backend", "Core"),
        QuickPackageInfo("pygments", "Syntax highlighting & lexical analysis toolkit", "Utilities")
    )
}
