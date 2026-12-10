package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

private const val RUBY_BLOCK_COMMENT = """^=(?:begin|end).*"""
private const val RUBY_COMMENT = """#.*"""
private const val RUBY_SYMBOL = """(?<![:\w]):[A-Za-z_]\w*[?!]?"""

private val rubyKeywords = listOf(
    "BEGIN",
    "END",
    "alias",
    "and",
    "begin",
    "break",
    "case",
    "class",
    "def",
    "defined",
    "do",
    "else",
    "elsif",
    "end",
    "false",
    "ensure",
    "for",
    "if",
    "in",
    "module",
    "next",
    "nil",
    "not",
    "or",
    "redo",
    "rescue",
    "retry",
    "return",
    "self",
    "super",
    "then",
    "true",
    "undef",
    "unless",
    "until",
    "when",
    "while",
    "yield",
    "_ENCODING_",
    "_LINE_",
    "_FILE_",
)

fun rubySyntaxHighlighter() = RegexSyntaxHighlighter(
    rules = listOf(
        RUBY_BLOCK_COMMENT to TokenType.COMMENT,
        RUBY_COMMENT to TokenType.COMMENT,
        DOUBLE_QUOTED to TokenType.STRING,
        SINGLE_QUOTED to TokenType.STRING,
        RUBY_SYMBOL to TokenType.ANNOTATION,
        NUMBER_PATTERN to TokenType.NUMBER,
    ),
    keywords = rubyKeywords,
    isType = ::isCapitalizedType,
)
