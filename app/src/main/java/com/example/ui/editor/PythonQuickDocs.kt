package com.example.ui.editor

import com.example.model.CodeSymbol
import com.example.model.QuickDocEntry
import com.example.model.SymbolKind

/**
 * 100% offline Quick-Docs dictionary for Python built-ins, common methods, and stdlib modules,
 * plus fast Code Outline extractor for `def` and `class` definitions.
 */
object PythonQuickDocs {

    val allEntries: List<QuickDocEntry> = listOf(
        QuickDocEntry("print", "print(*objects, sep=' ', end='\\n')", "Prints values to the terminal output stream.", "name = 'PyCraft'\nprint('Hello,', name, sep=' ')", "Built-in"),
        QuickDocEntry("input", "input(prompt='') -> str", "Reads a line of text interactively from the user.", "age = int(input('Enter your age: '))\nprint(f'Next year: {age + 1}')", "Built-in"),
        QuickDocEntry("len", "len(obj) -> int", "Returns the number of items in a string, list, dict, or collection.", "nums = [10, 20, 30]\nprint('Length:', len(nums))", "Built-in"),
        QuickDocEntry("range", "range(start, stop[, step])", "Generates an immutable sequence of integers for loops.", "for i in range(1, 6, 2):\n    print(i)", "Built-in"),
        QuickDocEntry("int", "int(x=0, base=10) -> int", "Converts a number or numeric string into an integer.", "n = int('42')\nprint(n * 2)", "Type"),
        QuickDocEntry("float", "float(x=0.0) -> float", "Converts a string or integer to a floating-point number.", "price = float('19.95')\nprint(round(price * 1.08, 2))", "Type"),
        QuickDocEntry("str", "str(object='') -> str", "Converts any object to its human-readable string representation.", "score = 98\nprint('Score: ' + str(score))", "Type"),
        QuickDocEntry("bool", "bool(x=False) -> bool", "Evaluates the truthiness of an object (True or False).", "print(bool(0), bool('hi'))\nprint(bool([]), bool([1]))", "Type"),
        QuickDocEntry("list", "list(iterable=()) -> list", "Creates a mutable ordered list from an iterable.", "chars = list('python')\nprint(chars)", "Collection"),
        QuickDocEntry("dict", "dict(**kwargs) -> dict", "Creates a mutable key-value dictionary mapping.", "user = dict(name='Ada', role='dev')\nprint(user['name'])", "Collection"),
        QuickDocEntry("set", "set(iterable=()) -> set", "Creates an unordered collection of unique elements.", "unique = set([1, 2, 2, 3])\nprint(unique)", "Collection"),
        QuickDocEntry("tuple", "tuple(iterable=()) -> tuple", "Creates an immutable ordered tuple sequence.", "point = tuple([10, 20])\nprint(point[0], point[1])", "Collection"),
        QuickDocEntry("append", "list.append(item)", "Adds a single element to the end of a list in place.", "items = ['a', 'b']\nitems.append('c')\nprint(items)", "List Method"),
        QuickDocEntry("extend", "list.extend(iterable)", "Appends all elements from another iterable to the list.", "a = [1, 2]\na.extend([3, 4])\nprint(a)", "List Method"),
        QuickDocEntry("pop", "list.pop([index=-1]) -> item", "Removes and returns the item at index (default last).", "stack = [10, 20, 30]\nprint(stack.pop(), stack)", "List Method"),
        QuickDocEntry("sort", "list.sort(key=None, reverse=False)", "Sorts a list in place in ascending or descending order.", "nums = [4, 1, 3, 2]\nnums.sort(reverse=True)\nprint(nums)", "List Method"),
        QuickDocEntry("split", "str.split(sep=None, maxsplit=-1) -> list", "Splits a string into a list of substrings using sep.", "csv = 'red,green,blue'\nprint(csv.split(','))", "String Method"),
        QuickDocEntry("join", "str.join(iterable) -> str", "Joins a sequence of strings with the separator string.", "words = ['PyCraft', 'IDE']\nprint(' - '.join(words))", "String Method"),
        QuickDocEntry("strip", "str.strip([chars]) -> str", "Removes leading and trailing whitespace or specified chars.", "raw = '  hello  '\nprint(raw.strip())", "String Method"),
        QuickDocEntry("replace", "str.replace(old, new[, count]) -> str", "Returns a copy with occurrences of old replaced by new.", "msg = 'Hello World'\nprint(msg.replace('World', 'Python'))", "String Method"),
        QuickDocEntry("format", "str.format(*args, **kwargs) -> str", "Formats placeholders {} inside a string template.", "tpl = '{} scored {:.1f}%'\nprint(tpl.format('Sam', 94.5))", "String Method"),
        QuickDocEntry("open", "open(file, mode='r', encoding='utf-8')", "Opens a workspace file for reading ('r') or writing ('w').", "with open('notes.txt', 'w') as f:\n    f.write('Hello PyCraft!\\n')", "I/O"),
        QuickDocEntry("enumerate", "enumerate(iterable, start=0)", "Yields (index, value) pairs while looping over an iterable.", "for idx, val in enumerate(['a', 'b'], 1):\n    print(idx, val)", "Iteration"),
        QuickDocEntry("zip", "zip(*iterables)", "Pairs elements from multiple iterables side by side.", "for k, v in zip(['a', 'b'], [1, 2]):\n    print(k, '=', v)", "Iteration"),
        QuickDocEntry("sorted", "sorted(iterable, key=None, reverse=False) -> list", "Returns a new sorted list without modifying the original.", "names = ['Zoe', 'Amy', 'Ben']\nprint(sorted(names))", "Built-in"),
        QuickDocEntry("sum", "sum(iterable, start=0)", "Adds all numeric items in an iterable together.", "prices = [4.5, 2.5, 3.0]\nprint('Total:', sum(prices))", "Math"),
        QuickDocEntry("min", "min(iterable, *[, key])", "Returns the smallest item in an iterable or arguments.", "print(min([9, 3, 7, 1]))", "Math"),
        QuickDocEntry("max", "max(iterable, *[, key])", "Returns the largest item in an iterable or arguments.", "print(max([9, 3, 7, 1]))", "Math"),
        QuickDocEntry("abs", "abs(x)", "Returns the absolute (non-negative) value of a number.", "print(abs(-42), abs(3.14))", "Math"),
        QuickDocEntry("round", "round(number[, ndigits])", "Rounds a float to the nearest integer or ndigits decimals.", "print(round(3.14159, 2))", "Math"),
        QuickDocEntry("map", "map(function, iterable)", "Applies a function to every element of an iterable.", "squares = list(map(lambda x: x * x, [1, 2, 3]))\nprint(squares)", "Functional"),
        QuickDocEntry("filter", "filter(function, iterable)", "Keeps only elements where function(item) is True.", "evens = list(filter(lambda x: x % 2 == 0, range(8)))\nprint(evens)", "Functional"),
        QuickDocEntry("isinstance", "isinstance(obj, classinfo) -> bool", "Checks whether an object is an instance of a given type.", "print(isinstance(42, int), isinstance('a', (int, str)))", "Inspection"),
        QuickDocEntry("type", "type(object)", "Returns the class/type of an object.", "print(type(3.14), type([1, 2]))", "Inspection"),
        QuickDocEntry("get", "dict.get(key, default=None)", "Safely retrieves a dictionary value without raising KeyError.", "cfg = {'theme': 'dark'}\nprint(cfg.get('font', 14))", "Dict Method"),
        QuickDocEntry("items", "dict.items()", "Returns key-value tuple pairs for iterating over a dict.", "for k, v in {'a': 1, 'b': 2}.items():\n    print(k, v)", "Dict Method"),
        QuickDocEntry("keys", "dict.keys()", "Returns a view of all keys in the dictionary.", "d = {'x': 10, 'y': 20}\nprint(list(d.keys()))", "Dict Method"),
        QuickDocEntry("values", "dict.values()", "Returns a view of all values in the dictionary.", "d = {'x': 10, 'y': 20}\nprint(sum(d.values()))", "Dict Method"),
        QuickDocEntry("math", "import math", "Standard math module: sqrt, pi, sin, cos, floor, ceil, gcd.", "import math\nprint(math.sqrt(81), round(math.pi, 4))", "Stdlib"),
        QuickDocEntry("random", "import random", "Random numbers and sampling: randint, choice, shuffle.", "import random\nprint(random.randint(1, 100))", "Stdlib"),
        QuickDocEntry("json", "import json", "Encode and decode JSON strings with dumps() and loads().", "import json\nprint(json.dumps({'ok': True, 'count': 3}))", "Stdlib"),
        QuickDocEntry("os", "import os", "Workspace files & paths: listdir, getcwd, makedirs, path.", "import os\nprint(os.listdir('.'))", "Stdlib"),
        QuickDocEntry("re", "import re", "Regular expressions: search, findall, sub, match.", "import re\nprint(re.findall(r'\\d+', 'a12 b34'))", "Stdlib"),
        QuickDocEntry("datetime", "import datetime", "Dates, timestamps, and timedeltas.", "import datetime\nprint(datetime.date.today())", "Stdlib")
    )

    private val lookupMap: Map<String, QuickDocEntry> = allEntries.associateBy { it.symbol.lowercase() }

    private val DEF_OUTLINE_REGEX = Regex("""^(\s*)(?:async\s+)?def\s+([A-Za-z_][A-Za-z0-9_]*)\s*(\([^)]*\))""")
    private val CLASS_OUTLINE_REGEX = Regex("""^(\s*)class\s+([A-Za-z_][A-Za-z0-9_]*)(?:\s*(\([^)]*\)))?""")

    fun lookup(symbol: String): QuickDocEntry? = lookupMap[symbol.trim().lowercase()]

    fun search(query: String): List<QuickDocEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return allEntries
        val exact = allEntries.filter { it.symbol.lowercase() == q }
        val starts = allEntries.filter { it.symbol.lowercase().startsWith(q) && it.symbol.lowercase() != q }
        val contains = allEntries.filter {
            !it.symbol.lowercase().startsWith(q) &&
                (it.symbol.lowercase().contains(q) || it.summary.lowercase().contains(q) || it.category.lowercase().contains(q))
        }
        return exact + starts + contains
    }

    /**
     * Extracts the Python identifier word under or directly adjacent to [cursor].
     */
    fun extractSymbolAtCursor(code: String, cursor: Int): String? {
        if (code.isEmpty()) return null
        var idx = cursor.coerceIn(0, code.length)
        if (idx == code.length || !isIdentChar(code[idx])) {
            if (idx > 0 && isIdentChar(code[idx - 1])) {
                idx -= 1
            } else {
                return null
            }
        }
        var start = idx
        while (start > 0 && isIdentChar(code[start - 1])) start--
        var end = idx
        while (end < code.length && isIdentChar(code[end])) end++
        val word = code.substring(start, end)
        return word.takeIf { it.isNotEmpty() && !it[0].isDigit() }
    }

    /**
     * Extracts all `class` and `def` symbols from [code] with 1-based line numbers for Outline navigation.
     */
    fun extractCodeOutline(code: String): List<CodeSymbol> {
        if (code.isBlank()) return emptyList()
        val symbols = mutableListOf<CodeSymbol>()
        val lines = code.split("\n")
        for (idx in lines.indices) {
            val line = lines[idx]
            CLASS_OUTLINE_REGEX.find(line)?.let { match ->
                val indent = match.groupValues[1].replace("\t", "    ").length / 4
                val name = match.groupValues[2]
                val bases = match.groupValues[3]
                symbols.add(
                    CodeSymbol(
                        name = name,
                        signature = "class $name$bases",
                        lineNumber = idx + 1,
                        kind = SymbolKind.CLASS,
                        indentLevel = indent
                    )
                )
                continue
            }
            DEF_OUTLINE_REGEX.find(line)?.let { match ->
                val indent = match.groupValues[1].replace("\t", "    ").length / 4
                val name = match.groupValues[2]
                val params = match.groupValues[3]
                symbols.add(
                    CodeSymbol(
                        name = name,
                        signature = "def $name$params",
                        lineNumber = idx + 1,
                        kind = if (indent > 0) SymbolKind.METHOD else SymbolKind.FUNCTION,
                        indentLevel = indent
                    )
                )
            }
        }
        return symbols
    }

    private fun isIdentChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_'
}
