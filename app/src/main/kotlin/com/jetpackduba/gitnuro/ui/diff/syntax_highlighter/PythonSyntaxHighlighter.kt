package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

private const val PYTHON_COMMENT = """#.*"""
private const val PYTHON_TRIPLE_QUOTED = """(?i:[rbfu]{0,2})(?:"{3}(?:.*?"{3}|.*$)|'{3}(?:.*?'{3}|.*$))"""
private const val PYTHON_STRING = """(?i:[rbfu]{0,2})(?:"(?:[^"\\]|\\.)*+(?:"|$)|'(?:[^'\\]|\\.)*+(?:'|$))"""
private const val PYTHON_DECORATOR = """^\s*@[A-Za-z_][\w.]*"""

private val pythonKeywords = listOf(
    "False",
    "await",
    "else",
    "import",
    "pass",
    "None",
    "break",
    "except",
    "in",
    "raise",
    "True",
    "class",
    "finally",
    "is",
    "return",
    "and",
    "continue",
    "for",
    "lambda",
    "try",
    "as",
    "def",
    "from",
    "nonlocal",
    "while",
    "assert",
    "del",
    "global",
    "not",
    "with",
    "async",
    "elif",
    "if",
    "or",
    "yield",
)

fun pythonSyntaxHighlighter() = RegexSyntaxHighlighter(
    rules = listOf(
        PYTHON_COMMENT to TokenType.COMMENT,
        PYTHON_TRIPLE_QUOTED to TokenType.STRING,
        PYTHON_STRING to TokenType.STRING,
        PYTHON_DECORATOR to TokenType.ANNOTATION,
        NUMBER_PATTERN to TokenType.NUMBER,
    ),
    keywords = pythonKeywords,
    isType = ::isCapitalizedType,
)
