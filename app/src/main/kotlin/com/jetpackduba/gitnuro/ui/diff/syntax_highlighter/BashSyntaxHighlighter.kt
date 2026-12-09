package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

private const val BASH_COMMENT = """(?:^|(?<=\s))#.*"""
private const val BASH_SINGLE_QUOTED = """'[^']*(?:'|$)"""
private const val BASH_VARIABLE = """\$(?:\{[^}]*\}?|[A-Za-z_]\w*|[0-9@#?$!*-])"""
private const val BASH_TEST_BRACKETS = """\[\[|\]\]"""

private val bashKeywords = listOf(
    "case",
    "coproc",
    "do",
    "done",
    "elif",
    "else",
    "esac",
    "fi",
    "for",
    "function",
    "if",
    "in",
    "select",
    "then",
    "until",
    "while",
    "time",
)

fun bashSyntaxHighlighter() = RegexSyntaxHighlighter(
    rules = listOf(
        BASH_COMMENT to TokenType.COMMENT,
        DOUBLE_QUOTED to TokenType.STRING,
        BASH_SINGLE_QUOTED to TokenType.STRING,
        BASH_VARIABLE to TokenType.TYPE,
        BASH_TEST_BRACKETS to TokenType.KEYWORD,
        NUMBER_PATTERN to TokenType.NUMBER,
    ),
    keywords = bashKeywords,
)
