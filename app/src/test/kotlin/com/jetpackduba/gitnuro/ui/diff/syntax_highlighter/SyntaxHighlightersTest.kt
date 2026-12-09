package com.jetpackduba.gitnuro.ui.diff.syntax_highlighter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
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

    private fun assertHas(highlighter: SyntaxHighlighter, line: String, vararg expected: Pair<String, TokenType>) {
        val actual = tokens(highlighter, line)
        expected.forEach { assertTrue(it in actual, "$it not in $actual for: $line") }
    }

    @Test
    fun kotlin() {
        val kotlin = kotlinSyntaxHighlighter()

        assertHas(
            kotlin, "class UserService(private val repo: Repository) { // c",
            "class" to KEYWORD, "UserService" to TYPE, "private" to KEYWORD, "Repository" to TYPE, "// c" to COMMENT,
        )
        assertHas(kotlin, "val x = y as? String", "as?" to KEYWORD, "String" to TYPE)
        assertHas(kotlin, "if (a !in b) return", "!in" to KEYWORD, "if" to KEYWORD)
        assertHas(kotlin, "val s = \"\"\"raw\"\"\"", "\"\"\"raw\"\"\"" to STRING)
        assertHas(kotlin, "@Composable fun Foo()", "@Composable" to ANNOTATION, "fun" to KEYWORD, "Foo" to TYPE)
        assertHas(kotlin, "val n = 1_000L", "1_000L" to NUMBER)
    }

    @Test
    fun rust() {
        val rust = rustSyntaxHighlighter()

        assertHas(rust, "println!(\"hi {}\", 1);", "println!" to ANNOTATION, "\"hi {}\"" to STRING, "1" to NUMBER)
        assertHas(rust, "#[derive(Debug)]", "#[derive(Debug)]" to ANNOTATION)
        assertHas(rust, "let c = 'x';", "'x'" to STRING)
        assertHas(rust, "fn f<'a>(s: &'a str) -> Foo", "fn" to KEYWORD, "'a" to ANNOTATION, "Foo" to TYPE)
    }

    @Test
    fun python() {
        val python = pythonSyntaxHighlighter()

        assertEquals(listOf("# comment" to COMMENT), tokens(python, "    # comment"))
        assertHas(python, "def foo(self): return f\"a{b}\"  # x", "def" to KEYWORD, "f\"a{b}\"" to STRING, "# x" to COMMENT)
        assertHas(python, "@app.route(\"/\")", "@app.route" to ANNOTATION, "\"/\"" to STRING)
        assertHas(python, "class Foo(Base):", "class" to KEYWORD, "Foo" to TYPE, "Base" to TYPE)
    }

    @Test
    fun go() {
        assertHas(
            goSyntaxHighlighter(), "func (s *Server) Run() error { // x",
            "func" to KEYWORD, "Server" to TYPE, "error" to KEYWORD, "// x" to COMMENT,
        )
        assertHas(goSyntaxHighlighter(), "s := `raw`", "`raw`" to STRING)
    }

    @Test
    fun cSharp() {
        assertHas(
            cSharpSyntaxHighlighter(), "    [HttpGet] public async Task<IActionResult> Get()",
            "[HttpGet]" to ANNOTATION, "public" to KEYWORD, "Task" to TYPE, "IActionResult" to TYPE,
        )
        assertHas(cSharpSyntaxHighlighter(), "var s = \$\"a{b}\";", "\$\"a{b}\"" to STRING)
    }

    @Test
    fun cpp() {
        val cpp = cppSyntaxHighlighter()

        assertEquals(listOf("#include" to ANNOTATION, "<vector>" to STRING), tokens(cpp, "#include <vector>"))
        assertHas(cpp, "std::size_t n = 0;", "size_t" to TYPE, "0" to NUMBER)
    }

    @Test
    fun php() {
        val php = phpSyntaxHighlighter()

        assertHas(php, "<?php", "<?php" to KEYWORD)
        assertHas(php, "return TRUE; # x", "return" to KEYWORD, "TRUE" to KEYWORD, "# x" to COMMENT)
        assertHas(php, "#[Route('/a')]", "#[Route('/a')]" to ANNOTATION)
    }

    @Test
    fun ruby() {
        val ruby = rubySyntaxHighlighter()

        assertHas(ruby, "class Foo < Bar", "class" to KEYWORD, "Foo" to TYPE, "Bar" to TYPE)
        assertHas(ruby, "x = :name # c", ":name" to ANNOTATION, "# c" to COMMENT)
    }

    @Test
    fun dart() {
        assertHas(
            dartSyntaxHighlighter(), "@override Widget build(BuildContext context)",
            "@override" to ANNOTATION, "Widget" to TYPE, "BuildContext" to TYPE,
        )
    }

    @Test
    fun swift() {
        val swift = swiftSyntaxHighlighter()

        assertHas(swift, "@State private var name: String = \"x\"", "@State" to ANNOTATION, "String" to TYPE, "\"x\"" to STRING)
        assertHas(swift, "#if DEBUG", "#if" to ANNOTATION)
    }

    @Test
    fun scala() {
        assertHas(scalaSyntaxHighlighter(), "@tailrec def f(c: Char) = 'x'", "@tailrec" to ANNOTATION, "Char" to TYPE, "'x'" to STRING)
    }

    @Test
    fun lua() {
        val lua = luaSyntaxHighlighter()

        assertEquals(listOf("-- c" to COMMENT), tokens(lua, "-- c"))
        assertHas(lua, "local s = [[a]]", "local" to KEYWORD, "[[a]]" to STRING)
    }

    @Test
    fun objectiveC() {
        val objc = objectiveCSyntaxHighlighter()

        assertHas(objc, "@interface Foo : NSObject", "@interface" to KEYWORD, "NSObject" to TYPE)
        assertHas(objc, "#import <Foundation/Foundation.h>", "#import" to ANNOTATION, "<Foundation/Foundation.h>" to STRING)
        assertHas(objc, "NSString *s = @\"x\";", "NSString" to TYPE, "@\"x\"" to STRING)
    }

    @Test
    fun bash() {
        val bash = bashSyntaxHighlighter()

        assertHas(bash, "echo \"\$HOME\" # c", "\"\$HOME\"" to STRING, "# c" to COMMENT)
        assertHas(bash, "if [[ -n \$x ]]; then", "if" to KEYWORD, "[[" to KEYWORD, "]]" to KEYWORD, "\$x" to TYPE)
        assertEquals(listOf("#!/bin/bash" to COMMENT), tokens(bash, "#!/bin/bash"))
    }
}
