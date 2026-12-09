package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

private const val LUA_COMMENT = """--\[\[.*?(?:\]\]|$)|--.*"""
private const val LUA_LONG_STRING = """\[\[.*?(?:\]\]|$)"""

private val luaKeywords = listOf(
    "and",
    "break",
    "do",
    "else",
    "elseif",
    "end",
    "false",
    "for",
    "function",
    "if",
    "in",
    "local",
    "nil",
    "not",
    "or",
    "repeat",
    "return",
    "then",
    "true",
    "until",
    "while",
)

fun luaSyntaxHighlighter() = RegexSyntaxHighlighter(
    rules = listOf(
        LUA_COMMENT to TokenType.COMMENT,
        LUA_LONG_STRING to TokenType.STRING,
        DOUBLE_QUOTED to TokenType.STRING,
        SINGLE_QUOTED to TokenType.STRING,
        NUMBER_PATTERN to TokenType.NUMBER,
    ),
    keywords = luaKeywords,
)
