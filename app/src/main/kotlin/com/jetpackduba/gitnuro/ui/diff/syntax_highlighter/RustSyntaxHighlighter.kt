package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

private const val RUST_CHAR = """'(?:[^'\\]|\\.[^']*)'"""
private const val RUST_ATTRIBUTE = """#!?\[.*?\]"""
private const val RUST_LIFETIME = """'[A-Za-z_]\w*"""
private const val RUST_MACRO = """[A-Za-z_]\w*!(?=[(\[{])"""
private const val RUST_NUMBER = """\b(?:0[xX][\da-fA-F_]+|0[bB][01_]+|0[oO][0-7_]+|\d[\d_]*(?:\.\d[\d_]*)?(?:[eE][+-]?\d+)?)(?:[ui](?:8|16|32|64|128|size)|f32|f64)?\b"""

private val rustKeywords = listOf(
    "as",
    "async",
    "await",
    "break",
    "const",
    "continue",
    "crate",
    "dyn",
    "else",
    "enum",
    "extern",
    "false",
    "fn",
    "for",
    "if",
    "impl",
    "in",
    "let",
    "loop",
    "match",
    "mod",
    "move",
    "mut",
    "pub",
    "ref",
    "return",
    "Self",
    "self",
    "static",
    "struct",
    "super",
    "trait",
    "true",
    "type",
    "union",
    "unsafe",
    "use",
    "where",
    "while",
)

fun rustSyntaxHighlighter() = RegexSyntaxHighlighter(
    rules = listOf(
        C_COMMENT to TokenType.COMMENT,
        DOUBLE_QUOTED to TokenType.STRING,
        RUST_CHAR to TokenType.STRING,
        RUST_ATTRIBUTE to TokenType.ANNOTATION,
        RUST_LIFETIME to TokenType.ANNOTATION,
        RUST_MACRO to TokenType.ANNOTATION,
        RUST_NUMBER to TokenType.NUMBER,
    ),
    keywords = rustKeywords,
    isType = ::isCapitalizedType,
)
