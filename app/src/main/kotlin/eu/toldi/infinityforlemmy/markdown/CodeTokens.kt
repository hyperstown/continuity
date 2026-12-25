package eu.toldi.infinityforlemmy.markdown

import java.util.Locale

/**
 * Finds what to colour in code. A language is only known by its comments, its quotation marks and its words, which is enough
 * for the few lines that people post.
 */
internal object CodeTokens {
    enum class Kind { COMMENT, TEXT, NUMBER, WORD, ADDED, REMOVED }

    class Token(@JvmField val kind: Kind, @JvmField val start: Int, @JvmField val end: Int)

    /** @param words separated by spaces; null if everything counts that [word] matches */
    private class Language(comments: String, texts: String, words: String?, word: String = "[\\p{L}_$][\\w$]*", private val ignoresCase: Boolean = false) {
        private val words = words?.split(' ')?.toSet()
        // The numbers of these groups are used below, so the parts have no groups that count.
        val pattern = Regex("($comments)|($texts)|(\\b\\d\\w*(?:\\.\\d\\w*)?)|($word)")

        fun knows(word: String) = words == null || (if (ignoresCase) word.lowercase(Locale.ROOT) else word) in words
    }

    // What is not closed goes on to the end. Nothing here tries a long text again from the start, or needs much of the stack.
    private const val SLASHES = "//.*|/\\*[\\s\\S]*?(?:\\*/|\\z)"
    private const val HASH = "(?<![\\w$\"'\\\\])#.*"
    private const val DASHES = "--.*"
    private const val DOUBLE = "\"[^\"\\\\\\n]*+(?:\\\\.[^\"\\\\\\n]*+)*+\"?"
    private const val SINGLE = "'[^'\\\\\\n]*+(?:\\\\.[^'\\\\\\n]*+)*+'?"
    private const val BACKTICKS = "`[^`]*+`?"
    private const val TRIPLE = "\"\"\"[\\s\\S]*?(?:\"\"\"|\\z)"
    private const val QUOTES = "$DOUBLE|$SINGLE"
    private const val NOTHING = "(?!)"

    private const val C = "auto break case char const continue default do double else enum extern false float for goto if inline int long register " +
            "return short signed sizeof static struct switch true typedef union unsigned void volatile while bool NULL"
    private const val JAVASCRIPT = "as async await break case catch class const continue debugger default delete do else export extends false finally for " +
            "from function get if import in instanceof let new null of return set static super switch this throw true try typeof undefined var void while with yield"
    private const val CSS_WORD = "@[\\w-]+|[\\w-]+(?=\\s*:)"
    private const val INI_WORD = "(?m:^\\s*\\[[^\\]\\n]*\\]|^\\s*[\\w.-]+(?=\\s*[=:]))|\\b(?:true|false)\\b"
    private const val YAML_WORD = "(?m:^[\\s-]*[\\w./-]+(?=:(?:\\s|$)))|\\b(?:true|false|null)\\b"
    private const val HTML_WORD = "</?[A-Za-z][\\w:.-]*|/?>"

    private val languages: Map<String, Language> = listOf(
        "c h arduino objective objectivec objc" to Language(SLASHES, QUOTES, C),
        "cpp c++ cc cxx hpp" to Language(SLASHES, QUOTES, "$C catch class concept constexpr decltype delete explicit final friend namespace new noexcept " +
                "nullptr operator override private protected public requires template this throw try typename using virtual"),
        "csharp cs c#" to Language(SLASHES, QUOTES, "$C abstract as async await base byte catch checked class decimal delegate event explicit finally fixed " +
                "foreach get implicit in init interface internal is lock namespace new null object operator out override params partial private protected public " +
                "readonly record ref sealed set stackalloc string this throw try typeof uint ulong using var virtual when where with yield"),
        "java groovy" to Language(SLASHES, "$TRIPLE|$QUOTES", "abstract assert boolean break byte case catch char class const continue default do double else enum " +
                "extends false final finally float for if implements import instanceof int interface long native new null package permits private protected public " +
                "record return sealed short static super switch synchronized this throw throws transient true try var void volatile while yield"),
        "kotlin kt kts" to Language(SLASHES, "$TRIPLE|$QUOTES", "abstract actual annotation as break by catch class companion const constructor continue " +
                "crossinline data do else enum expect false final finally for fun if import in infix init inline inner interface internal is lateinit noinline null " +
                "object open operator out override package private protected public reified return sealed super suspend tailrec this throw true try typealias val " +
                "var vararg when where while"),
        "javascript js jsx mjs cjs" to Language(SLASHES, "$QUOTES|$BACKTICKS", JAVASCRIPT),
        "typescript ts tsx" to Language(SLASHES, "$QUOTES|$BACKTICKS", "$JAVASCRIPT abstract any boolean declare enum implements infer interface is keyof " +
                "namespace never number object override private protected public readonly satisfies string type unknown"),
        "json jsonc json5" to Language(SLASHES, QUOTES, "true false null"),
        "python py python3 gdscript" to Language(HASH, "$TRIPLE|'''[\\s\\S]*?(?:'''|\\z)|$QUOTES", "False None True and as assert async await break case class " +
                "continue def del elif else except finally for from func global if import in is lambda match nonlocal not or pass raise return self try var while with yield"),
        "rust rs" to Language(SLASHES, "$DOUBLE|'(?:\\\\[^\\n']+|[^'\\\\\\n])'", "Box Err None Ok Option Result Self Some String Vec as async await bool break char " +
                "const continue crate dyn else enum extern f32 f64 false fn for i128 i16 i32 i64 i8 if impl in isize let loop match mod move mut pub ref return self " +
                "static str struct super trait true type u128 u16 u32 u64 u8 union unsafe use usize where while"),
        "go golang" to Language(SLASHES, "$QUOTES|$BACKTICKS", "any append bool break byte case chan const continue default defer delete else error fallthrough false " +
                "float32 float64 for func go goto if import int int32 int64 interface iota len make map new nil package panic range return rune select string struct " +
                "switch true type uint uint32 uint64 var"),
        "swift" to Language(SLASHES, "$TRIPLE|$DOUBLE", "Any Bool Double Float Int Self String actor as associatedtype async await break case catch class continue " +
                "default defer deinit do else enum extension fallthrough false fileprivate final for func get guard if import in indirect init inout internal is lazy " +
                "let mutating nil open operator override private protocol public repeat return self set some static struct subscript super switch throw throws true try " +
                "typealias unowned var weak where while"),
        "php" to Language("$SLASHES|$HASH", QUOTES, "abstract and array as break callable case catch class clone const continue declare default do echo else elseif " +
                "empty enum extends false final finally fn for foreach function global if implements include instanceof interface isset match namespace new null or " +
                "print private protected public readonly require require_once return static switch throw trait true try unset use while yield"),
        "ruby rb" to Language(HASH, QUOTES, "alias and attr_accessor attr_reader begin break case class def do else elsif end ensure extend false for if in include " +
                "module next nil not or private protected public puts raise redo require require_relative rescue retry return self super then true undef unless until " +
                "when while yield"),
        "shell sh bash zsh fish" to Language("(?<!\\S)#.*", QUOTES, "alias case cd do done echo elif else esac eval exec exit export false fi for function if in " +
                "local printf pwd read readonly return set shift source sudo test then trap true unset until while"),
        "powershell ps1" to Language("<#[\\s\\S]*?(?:#>|\\z)|$HASH", QUOTES, "begin break catch class continue do else elseif end exit filter finally for foreach " +
                "function if in param process return switch throw trap try until using while", ignoresCase = true),
        "sql mysql postgresql postgres sqlite plsql" to Language("$DASHES|/\\*[\\s\\S]*?(?:\\*/|\\z)", "$QUOTES|$BACKTICKS", "add all alter and any as asc begin " +
                "between bigint boolean by cascade case char check column commit constraint create cross database date decimal default delete desc distinct drop else " +
                "end exists explain false foreign from full function grant group having if in index inner insert int integer into is join key left like limit not null " +
                "numeric offset on or order outer over partition primary real references returning right rollback select serial set smallint table text then timestamp " +
                "transaction trigger true union unique update using values varchar view when where with", ignoresCase = true),
        "lua" to Language("--\\[\\[[\\s\\S]*?(?:\\]\\]|\\z)|$DASHES", QUOTES, "and break do else elseif end false for function goto if in local nil not or repeat " +
                "return then true until while"),
        "perl pl" to Language(HASH, QUOTES, "and die do each else elsif eq for foreach if keys last lc length local my ne next no not or our package print push qw " +
                "require return scalar shift split sub undef unless until use values while"),
        "haskell hs" to Language("$DASHES|\\{-[\\s\\S]*?(?:-\\}|\\z)", DOUBLE, "False Just Nothing True case class data deriving do else forall if import in infixl " +
                "infixr instance let module newtype of qualified then type where"),
        "r" to Language(HASH, QUOTES, "FALSE Inf NA NULL NaN TRUE break else for function if in library next repeat return while"),
        "nix" to Language("$HASH|/\\*[\\s\\S]*?(?:\\*/|\\z)", "''[\\s\\S]*?(?:''|\\z)|$DOUBLE", "assert else false if import in inherit let null or rec then true with"),
        "dockerfile docker containerfile" to Language("(?m:^\\s*#.*)", QUOTES, "ADD ARG AS CMD COPY ENTRYPOINT ENV EXPOSE FROM HEALTHCHECK LABEL ONBUILD RUN SHELL " +
                "STOPSIGNAL USER VOLUME WORKDIR"),
        "makefile make mk" to Language(HASH, QUOTES, "define else endef endif export ifdef ifeq ifndef ifneq include override"),
        "css scss less" to Language(SLASHES, QUOTES, null, CSS_WORD),
        "ini toml conf cfg properties desktop" to Language("(?m:^\\s*[#;].*)|\\s#.*", QUOTES, null, INI_WORD),
        "yaml yml" to Language("(?<!\\S)#.*", QUOTES, null, YAML_WORD),
        "html xml svg xhtml vue svelte" to Language("<!--[\\s\\S]*?(?:-->|\\z)", "(?<==)(?:\"[^\"]*+\"?|'[^']*+'?)", null, HTML_WORD),
        "diff patch" to Language(NOTHING, NOTHING, null, NOTHING),
    ).flatMap { (names, language) -> names.split(' ').map { it to language } }.toMap()

    private val CHANGE = Regex("(?m)^[+-].*")

    /** @param info what stands behind the signs that open the block: the language, and maybe more */
    @JvmStatic
    fun find(info: String?, code: String): List<Token> {
        val name = info.orEmpty().trim().takeWhile { it.isLetterOrDigit() || it in "+#" }.lowercase(Locale.ROOT)
        val language = languages[name] ?: return emptyList()
        if (name == "diff" || name == "patch") {
            return CHANGE.findAll(code).map { Token(if (it.value[0] == '+') Kind.ADDED else Kind.REMOVED, it.range.first, it.range.last + 1) }.toList()
        }
        return language.pattern.findAll(code).mapNotNull { match ->
            val kind = when {
                match.groups[1] != null -> Kind.COMMENT
                match.groups[2] != null -> Kind.TEXT
                match.groups[3] != null -> Kind.NUMBER
                language.knows(match.value) -> Kind.WORD
                else -> null
            }
            kind?.let { Token(it, match.range.first, match.range.last + 1) }
        }.toList()
    }
}
