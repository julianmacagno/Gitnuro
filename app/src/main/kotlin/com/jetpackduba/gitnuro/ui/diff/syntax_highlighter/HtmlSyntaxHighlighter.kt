package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

private val markup = Regex(
    """(<!--.*?-->|<!--.*|^[^<]*?-->)|(</?[A-Za-z!][\w:.!-]*(?:"[^"]*"?|'[^']*'?|[^>"'])*+>?)"""
)
private val tagName = Regex("""^</?[A-Za-z!][\w:.!-]*""")
private val insideTag = Regex(""""[^"]*"?|'[^']*'?|[:@#]?[A-Za-z_][\w:.@-]*|/?>""")
private val attributeLine = Regex("""^\s*(?:[:@#]?[A-Za-z_][\w:.@-]*\s*=\s*["'{]|/?>\s*$)""")

class HtmlSyntaxHighlighter(private val otherLines: SyntaxHighlighter? = null) : SyntaxHighlighter() {
    override fun tokenize(text: String): List<Token> {
        val isAttributeLine = attributeLine.containsMatchIn(text)
        val isMarkup = isAttributeLine || text.trimStart().startsWith("<") || text.trimEnd().endsWith("-->")

        if (!isMarkup && otherLines != null) return otherLines.tokenize(text)

        val tokens = mutableListOf<Token>()

        if (isAttributeLine) {
            addAttributes(text, 0, tokens)
            return tokens
        }

        for (match in markup.findAll(text)) {
            val start = match.range.first

            if (match.groups[1] != null) {
                tokens.add(Token(start, match.range.last + 1, TokenType.COMMENT))
                continue
            }

            val tag = match.value
            val name = tagName.find(tag) ?: continue
            tokens.add(Token(start, start + name.value.length, TokenType.KEYWORD))
            addAttributes(tag.substring(name.value.length), start + name.value.length, tokens)
        }

        return tokens
    }

    private fun addAttributes(text: String, offset: Int, tokens: MutableList<Token>) {
        for (match in insideTag.findAll(text)) {
            val type = when (match.value[0]) {
                '"', '\'' -> TokenType.STRING
                '/', '>' -> TokenType.KEYWORD
                else -> TokenType.ANNOTATION
            }

            tokens.add(Token(offset + match.range.first, offset + match.range.last + 1, type))
        }
    }

    override fun isAnnotation(word: String) = false
    override fun isComment(line: String) = false
    override fun loadKeywords() = emptyList<String>()
}

fun htmlSyntaxHighlighter() = HtmlSyntaxHighlighter()

fun vueSyntaxHighlighter() = HtmlSyntaxHighlighter(otherLines = typeScriptSyntaxHighlighter())
