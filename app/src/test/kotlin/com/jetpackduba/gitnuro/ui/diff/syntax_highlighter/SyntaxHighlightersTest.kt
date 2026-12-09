package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import com.jetpackduba.gitnuro.ui.diff.syntax_highlighter.TokenType.*

class SyntaxHighlightersTest {
    private fun tokens(highlighter: SyntaxHighlighter, line: String) =
        highlighter.tokenize(line).map { line.substring(it.start, it.end).trim() to it.type }

    @Test
    fun java() {
        val java = javaSyntaxHighlighter()

        assertEquals(
            listOf("@Override" to ANNOTATION, "public" to KEYWORD, "String" to TYPE, "int" to KEYWORD, "// hi" to COMMENT),
            tokens(java, "    @Override public String foo(int x) { // hi"),
        )
        assertEquals(
            listOf("return" to KEYWORD, "\"a//b\"" to STRING, "42" to NUMBER),
            tokens(java, "return \"a//b\" + 42;"),
        )
        assertEquals(listOf("* @param x" to COMMENT), tokens(java, "     * @param x"))
        assertEquals(listOf("if" to KEYWORD, "null" to KEYWORD), tokens(java, "if(x==null){"))
    }

    @Test
    fun typeScript() {
        val ts = typeScriptSyntaxHighlighter()

        assertEquals(
            listOf("const" to KEYWORD, "`x \${b}`" to STRING, "// c" to COMMENT),
            tokens(ts, "const a = `x \${b}`; // c"),
        )
        assertEquals(
            listOf("import" to KEYWORD, "from" to KEYWORD, "'vue'" to STRING),
            tokens(ts, "import { A } from 'vue'"),
        )
        assertEquals(
            listOf("type" to KEYWORD, "Foo" to TYPE, "string" to KEYWORD),
            tokens(ts, "type Foo = string"),
        )
    }

    @Test
    fun sql() {
        val sql = sqlSyntaxHighlighter()

        assertEquals(
            listOf("select" to KEYWORD, "from" to KEYWORD, "where" to KEYWORD, "'2020-01-01'" to STRING, "-- x" to COMMENT),
            tokens(sql, "select id, name from users where created > '2020-01-01' -- x"),
        )
        assertEquals(
            listOf("WHERE" to KEYWORD, ":id" to ANNOTATION, "and" to KEYWORD, "@p" to ANNOTATION),
            tokens(sql, "WHERE id = :id and x = @p"),
        )
        assertEquals(listOf("int" to KEYWORD), tokens(sql, "x::int"))
    }

    @Test
    fun html() {
        assertEquals(
            listOf(
                "<div" to KEYWORD, "class" to ANNOTATION, "\"a\"" to STRING, ":id" to ANNOTATION, "\"b\"" to STRING,
                ">" to KEYWORD, "</div" to KEYWORD, ">" to KEYWORD,
            ),
            tokens(htmlSyntaxHighlighter(), "<div class=\"a\" :id=\"b\">text</div>"),
        )
        assertEquals(listOf("<!-- x -->" to COMMENT), tokens(htmlSyntaxHighlighter(), "<!-- x -->"))
    }

    @Test
    fun vueUsesMarkupOrScriptPerLine() {
        val vue = vueSyntaxHighlighter()

        assertEquals(listOf("const" to KEYWORD, "1" to NUMBER), tokens(vue, "const x = 1"))
        assertEquals(
            listOf("<MyComp" to KEYWORD, "v-if" to ANNOTATION, "\"ok\"" to STRING, "/>" to KEYWORD),
            tokens(vue, "    <MyComp v-if=\"ok\" />"),
        )
        assertEquals(listOf(":class" to ANNOTATION, "\"c\"" to STRING), tokens(vue, "    :class=\"c\""))
    }

    @Test
    fun css() {
        val css = CssSyntaxHighlighter(isScss = false)

        assertEquals(
            listOf("color" to ANNOTATION, "#fff" to NUMBER, "/* c */" to COMMENT),
            tokens(css, "  color: #fff; /* c */"),
        )
        assertEquals(listOf(".btn" to TYPE, ":hover" to ANNOTATION), tokens(css, ".btn:hover {"))
        assertEquals(
            listOf("margin" to ANNOTATION, "-4px" to NUMBER, "!important" to KEYWORD),
            tokens(css, "  margin: -4px auto !important;"),
        )
        assertEquals(emptyList<Pair<String, TokenType>>(), tokens(css, "* {"))
        assertEquals(listOf("@media" to KEYWORD, "768px" to NUMBER), tokens(css, "@media (min-width: 768px) {"))
    }

    @Test
    fun scss() {
        assertEquals(
            listOf("\$gap" to ANNOTATION, "8px" to NUMBER, "// x" to COMMENT),
            tokens(CssSyntaxHighlighter(isScss = true), "\$gap: 8px; // x"),
        )
    }

    @Test
    fun otherLanguagesKeepTheirBehaviour() {
        assertEquals(listOf("fun" to KEYWORD), tokens(KotlinSyntaxHighlighter(), "fun main()".substringBefore("main")))
        assertEquals(listOf("// c" to COMMENT), tokens(KotlinSyntaxHighlighter(), "  // c"))
    }
}
