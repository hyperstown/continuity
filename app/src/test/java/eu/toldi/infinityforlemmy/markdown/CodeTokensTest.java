package eu.toldi.infinityforlemmy.markdown;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CodeTokensTest {

    private static String find(String language, String code) {
        StringBuilder found = new StringBuilder();
        for (CodeTokens.Token token : CodeTokens.find(language, code)) {
            found.append(token.kind).append('[').append(code, token.start, token.end).append("] ");
        }
        return found.toString().trim();
    }

    @Test
    public void wordsNumbersTextsAndCommentsAreFound() {
        assertEquals("WORD[val] NUMBER[12] COMMENT[// not \"text\"]", find("kotlin", "val x1 = 12 // not \"text\""));
        assertEquals("WORD[val] TEXT[\"a \\\" // b\"]", find("kt", "val link = \"a \\\" // b\""));
        assertEquals("WORD[def] WORD[return] NUMBER[1.5] COMMENT[# all]", find("python", "def f(): return 1.5 # all"));
        assertEquals("TEXT[\"\"\"a\n# b\"\"\"] COMMENT[# c]", find("py", "\"\"\"a\n# b\"\"\" # c"));
        assertEquals("WORD[SELECT] WORD[from] COMMENT[-- rows]", find("sql", "SELECT * from t -- rows"));
        assertEquals("WORD[let] WORD[str] TEXT['b']", find("rust", "let x: &'a str = 'b';"));
        assertEquals("WORD[echo] TEXT[\"$a#1\"]", find("bash", "echo \"$a#1\" b#c"));
    }

    @Test
    public void otherKindsOfTextHaveTheirOwnRules() {
        assertEquals("ADDED[+new] REMOVED[-old]", find("diff", "+new\n-old\n same"));
        assertEquals("WORD[<a] TEXT[\"x\"] WORD[>] WORD[</a] WORD[>] COMMENT[<!-- end -->]", find("html", "<a href=\"x\">it's</a><!-- end -->"));
        assertEquals("WORD[name] TEXT[\"x\"] COMMENT[# note]", find("yaml", "name: \"x\" # note"));
        assertEquals("WORD[[server]] WORD[port] NUMBER[80]", find("toml", "[server]\nport = 80"));
        assertEquals("WORD[color] COMMENT[/* red */]", find("css", "a { color: #f00 } /* red */"));
    }

    @Test
    public void theLanguageIsTheFirstWordBehindTheSigns() {
        assertEquals("WORD[fn]", find("Rust,ignore", "fn main() {}"));
        assertEquals("WORD[int]", find(" c++ title=\"a\"", "int main() {}"));
        assertEquals("", find("text", "int main() {}"));
        assertEquals("", find("", "int main() {}"));
        assertEquals("", find(null, "int main() {}"));
    }

    @Test
    public void whatIsNotClosedGoesOnToTheEnd() {
        assertEquals("WORD[int] COMMENT[/* open\nreturn]", find("c", "int a; /* open\nreturn"));
        assertEquals("TEXT[\"open] WORD[return]", find("c", "\"open\nreturn"));
    }

    @Test
    public void longCodeIsNoProblem() {
        StringBuilder code = new StringBuilder("\"");
        for (int i = 0; i < 100_000; i++) {
            code.append("a\\n");
        }
        code.append("\" /* ");
        for (int i = 0; i < 100_000; i++) {
            code.append("* ");
        }
        assertEquals(2, CodeTokens.find("java", code.toString()).size());
        assertTrue(CodeTokens.find("java", code.reverse().toString()).size() > 0);
    }
}
