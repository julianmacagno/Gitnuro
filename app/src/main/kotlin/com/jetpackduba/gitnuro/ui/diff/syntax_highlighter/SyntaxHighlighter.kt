package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.jetpackduba.gitnuro.domain.extensions.removeLineDelimiters
import com.jetpackduba.gitnuro.theme.diffAnnotation
import com.jetpackduba.gitnuro.theme.diffComment
import com.jetpackduba.gitnuro.theme.diffKeyword
import com.jetpackduba.gitnuro.theme.diffNumber
import com.jetpackduba.gitnuro.theme.diffString
import com.jetpackduba.gitnuro.theme.diffType

enum class TokenType { COMMENT, STRING, KEYWORD, NUMBER, ANNOTATION, TYPE }

data class Token(val start: Int, val end: Int, val type: TokenType)

data class SyntaxColors(
    val comment: Color,
    val keyword: Color,
    val annotation: Color,
    val string: Color,
    val number: Color,
    val type: Color,
) {
    fun of(tokenType: TokenType): Color = when (tokenType) {
        TokenType.COMMENT -> comment
        TokenType.STRING -> string
        TokenType.KEYWORD -> keyword
        TokenType.NUMBER -> number
        TokenType.ANNOTATION -> annotation
        TokenType.TYPE -> type
    }
}

@Composable
fun syntaxColors(): SyntaxColors {
    val colors = MaterialTheme.colors

    return SyntaxColors(
        comment = colors.diffComment,
        keyword = colors.diffKeyword,
        annotation = colors.diffAnnotation,
        string = colors.diffString,
        number = colors.diffNumber,
        type = colors.diffType,
    )
}

abstract class SyntaxHighlighter {
    private val keywords: Set<String> by lazy { loadKeywords().toHashSet() }

    open fun tokenize(text: String): List<Token> {
        if (isComment(text.trimStart())) return listOf(Token(0, text.length, TokenType.COMMENT))

        val tokens = mutableListOf<Token>()
        var start = 0

        for (word in text.split(" ")) {
            val end = start + word.length

            when {
                keywords.contains(word) -> tokens.add(Token(start, end, TokenType.KEYWORD))
                isAnnotation(word) -> tokens.add(Token(start, end, TokenType.ANNOTATION))
            }

            start = end + 1
        }

        return tokens
    }

    fun syntaxHighlight(annotatedString: AnnotatedString, colors: SyntaxColors): AnnotatedString {
        val builder = AnnotatedString.Builder()
        builder.append(annotatedString)

        for (token in tokenize(annotatedString.text)) {
            builder.addStyle(SpanStyle(color = colors.of(token.type)), token.start, token.end)
        }

        return builder.toAnnotatedString()
    }

    @Composable
    fun syntaxHighlight(text: String): AnnotatedString {
        val cleanText = text.replace("\t", "    ").removeLineDelimiters()

        return syntaxHighlight(AnnotatedString(cleanText), syntaxColors())
    }

    abstract fun isAnnotation(word: String): Boolean
    abstract fun isComment(line: String): Boolean
    abstract fun loadKeywords(): List<String>
}

fun getSyntaxHighlighterFromExtension(extension: String?): SyntaxHighlighter {
    val matchingHighlightLanguage = HighlightLanguagesSupported.entries.firstOrNull { language ->
        language.extensions.contains(extension)
    }

    return matchingHighlightLanguage?.highlighter ?: defaultHighlighter
}

private val defaultHighlighter = DefaultSyntaxHighlighter()

private enum class HighlightLanguagesSupported(val extensions: List<String>, create: () -> SyntaxHighlighter) {
    Kotlin(listOf("kt", "kts"), { kotlinSyntaxHighlighter() }),
    Rust(listOf("rs"), { rustSyntaxHighlighter() }),
    TypeScript(listOf("js", "jsx", "ts", "tsx", "mjs", "cjs"), { typeScriptSyntaxHighlighter() }),
    Vue(listOf("vue", "astro", "svelte"), { vueSyntaxHighlighter() }),
    Html(listOf("html", "htm"), { htmlSyntaxHighlighter() }),
    Css(listOf("css"), { CssSyntaxHighlighter(isScss = false) }),
    Scss(listOf("scss", "less"), { CssSyntaxHighlighter(isScss = true) }),
    Python(listOf("py"), { pythonSyntaxHighlighter() }),
    Java(listOf("java"), { javaSyntaxHighlighter() }),
    CSharp(listOf("cs"), { cSharpSyntaxHighlighter() }),
    Cpp(listOf("c", "cpp", "c", "h", "hh", "hpp"), { cppSyntaxHighlighter() }), // C files also included
    PHP(listOf("php"), { phpSyntaxHighlighter() }),
    SQL(listOf("sql"), { sqlSyntaxHighlighter() }),
    Ruby(listOf("rb"), { rubySyntaxHighlighter() }),
    Go(listOf("go"), { goSyntaxHighlighter() }),
    Dart(listOf("dart"), { dartSyntaxHighlighter() }),
    Swift(listOf("swift"), { swiftSyntaxHighlighter() }),
    Scala(listOf("scala", "sc"), { scalaSyntaxHighlighter() }),
    Lua(listOf("lua"), { luaSyntaxHighlighter() }),
    ObjectiveC(listOf("m", "mm"), { objectiveCSyntaxHighlighter() }),
    Bash(listOf("sh", "bash", "zsh"), { bashSyntaxHighlighter() });

    val highlighter: SyntaxHighlighter by lazy(create)
}