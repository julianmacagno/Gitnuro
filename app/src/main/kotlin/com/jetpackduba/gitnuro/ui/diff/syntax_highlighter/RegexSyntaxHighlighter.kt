package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

private const val IDENTIFIER = """[A-Za-z_$][\w$]*"""

const val C_COMMENT = """//.*|/\*.*?(?:\*/|$)|^\s*\*(?:/.*|\s.*)?$"""
const val DOUBLE_QUOTED = """"(?:[^"\\]|\\.)*+(?:"|$)"""
const val SINGLE_QUOTED = """'(?:[^'\\]|\\.)*+(?:'|$)"""
const val BACKTICK_QUOTED = """`(?:[^`\\]|\\.)*+(?:`|$)"""
const val ANNOTATION_PATTERN = """@[A-Za-z_][\w.]*"""
const val NUMBER_PATTERN = """\b(?:0[xX][\da-fA-F_]+|0[bB][01_]+|\d[\d_]*(?:\.\d[\d_]*)?(?:[eE][+-]?\d+)?)[uUlLfFdDnNmM]{0,3}\b"""
const val TRIPLE_DOUBLE_QUOTED = "\"\"\"(?:.*?\"\"\"|.*$)"
const val PREPROCESSOR = """^\s*#\s*\w+"""

fun isCapitalizedType(word: String) = word[0].isUpperCase() && word.any { it.isLowerCase() }

open class RegexSyntaxHighlighter(
    private val rules: List<Pair<String, TokenType>>,
    keywords: Collection<String> = emptyList(),
    caseInsensitiveKeywords: Collection<String> = emptyList(),
    private val isType: (String) -> Boolean = { false },
) : SyntaxHighlighter() {
    private val keywordSet = keywords.toHashSet()
    private val caseInsensitiveKeywordSet = caseInsensitiveKeywords.mapTo(HashSet()) { it.lowercase() }

    private val pattern = Regex(
        rules.mapIndexed { index, (rule, _) -> "(?<r$index>$rule)" }
            .plus("(?<id>$IDENTIFIER)")
            .joinToString("|")
    )

    override fun tokenize(text: String): List<Token> {
        val tokens = mutableListOf<Token>()

        for (match in pattern.findAll(text)) {
            val start = match.range.first
            val end = match.range.last + 1
            val ruleIndex = rules.indices.firstOrNull { match.groups["r$it"] != null }

            if (ruleIndex != null) {
                tokens.add(Token(start, end, rules[ruleIndex].second))
                continue
            }

            val word = match.value

            when {
                word in keywordSet || word.lowercase() in caseInsensitiveKeywordSet ->
                    tokens.add(Token(start, end, TokenType.KEYWORD))

                isType(word) -> tokens.add(Token(start, end, TokenType.TYPE))
            }
        }

        return tokens
    }

    override fun isAnnotation(word: String) = false
    override fun isComment(line: String) = false
    override fun loadKeywords() = emptyList<String>()
}
