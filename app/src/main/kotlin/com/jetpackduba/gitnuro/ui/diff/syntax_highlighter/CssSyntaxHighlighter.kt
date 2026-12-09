package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

private const val CSS_COMMENT = """/\*.*?(?:\*/|$)|^\s*\*(?:/.*|\s+(?![{,+>~\s]).*)?$"""
private const val SCSS_COMMENT = "//.*|$CSS_COMMENT"
private const val CSS_NUMBER = """(?<![\w-])-?(?:\d+\.?\d*|\.\d+)(?:%|[A-Za-z]+)?"""
private const val FUNCTION = """[A-Za-z][\w-]*(?=\()"""
private const val VARIABLE = """--[\w-]+|\$[\w-]+"""

private val declaration = Regex("""^\s*[\w$-]+\s*:(?:\s|[^{]*;\s*$)""")

class CssSyntaxHighlighter(isScss: Boolean) : SyntaxHighlighter() {
    private val comment = if (isScss) SCSS_COMMENT else CSS_COMMENT

    private val declarations = RegexSyntaxHighlighter(
        rules = listOf(
            comment to TokenType.COMMENT,
            DOUBLE_QUOTED to TokenType.STRING,
            SINGLE_QUOTED to TokenType.STRING,
            """(?<=url\()[^)"'\s][^)]*""" to TokenType.STRING,
            """^\s*[\w$-]+(?=\s*:)""" to TokenType.ANNOTATION,
            """!\s*(?:important|default|global)""" to TokenType.KEYWORD,
            """#[0-9a-fA-F]{3,8}\b""" to TokenType.NUMBER,
            CSS_NUMBER to TokenType.NUMBER,
            VARIABLE to TokenType.TYPE,
            FUNCTION to TokenType.KEYWORD,
        ),
    )

    private val selectors = RegexSyntaxHighlighter(
        rules = listOf(
            comment to TokenType.COMMENT,
            DOUBLE_QUOTED to TokenType.STRING,
            SINGLE_QUOTED to TokenType.STRING,
            """@[\w-]+""" to TokenType.KEYWORD,
            """[.#][A-Za-z_-][\w-]*""" to TokenType.TYPE,
            """::?[A-Za-z-]+""" to TokenType.ANNOTATION,
            VARIABLE to TokenType.TYPE,
            CSS_NUMBER to TokenType.NUMBER,
            FUNCTION to TokenType.KEYWORD,
        ),
    )

    override fun tokenize(text: String): List<Token> =
        if (declaration.containsMatchIn(text)) declarations.tokenize(text) else selectors.tokenize(text)

    override fun isAnnotation(word: String) = false
    override fun isComment(line: String) = false
    override fun loadKeywords() = emptyList<String>()
}
