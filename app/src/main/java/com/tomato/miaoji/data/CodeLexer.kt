package com.tomato.miaoji.data

enum class Tok {
    Keyword,
    Str,
    Comment,
    Number,
    Type,
    Plain,
}

data class Span(val start: Int, val end: Int, val kind: Tok)

// 轻量代码着色：按语言选择关键字表，识别注释、字符串、数字和大写开头的类型名
object CodeLexer {
    private val common =
        setOf(
            "if",
            "else",
            "for",
            "while",
            "return",
            "break",
            "continue",
            "true",
            "false",
            "null",
            "new",
            "class",
            "import",
            "try",
            "catch",
            "finally",
            "throw",
            "switch",
            "case",
            "default",
            "do",
            "in",
        )
    private val langs: Map<String, Set<String>> =
        mapOf(
            "kotlin" to
                setOf(
                    "fun",
                    "val",
                    "var",
                    "object",
                    "when",
                    "is",
                    "as",
                    "data",
                    "sealed",
                    "interface",
                    "override",
                    "private",
                    "internal",
                    "suspend",
                    "companion",
                    "package",
                    "this",
                    "super",
                    "enum",
                    "typealias",
                    "lateinit",
                    "init",
                ),
            "java" to
                setOf(
                    "public",
                    "private",
                    "protected",
                    "static",
                    "final",
                    "void",
                    "int",
                    "long",
                    "boolean",
                    "double",
                    "float",
                    "char",
                    "extends",
                    "implements",
                    "interface",
                    "package",
                    "this",
                    "super",
                    "enum",
                    "abstract",
                    "synchronized",
                ),
            "js" to
                setOf(
                    "function",
                    "const",
                    "let",
                    "var",
                    "async",
                    "await",
                    "export",
                    "from",
                    "of",
                    "typeof",
                    "instanceof",
                    "undefined",
                    "this",
                    "yield",
                    "extends",
                    "static",
                    "interface",
                    "type",
                    "enum",
                ),
            "python" to
                setOf(
                    "def",
                    "lambda",
                    "pass",
                    "elif",
                    "with",
                    "as",
                    "from",
                    "global",
                    "nonlocal",
                    "yield",
                    "async",
                    "await",
                    "not",
                    "and",
                    "or",
                    "is",
                    "None",
                    "True",
                    "False",
                    "self",
                    "raise",
                    "except",
                    "assert",
                    "del",
                ),
            "go" to
                setOf(
                    "func",
                    "package",
                    "var",
                    "const",
                    "type",
                    "struct",
                    "interface",
                    "map",
                    "chan",
                    "go",
                    "defer",
                    "select",
                    "range",
                    "nil",
                    "fallthrough",
                ),
            "rust" to
                setOf(
                    "fn",
                    "let",
                    "mut",
                    "pub",
                    "impl",
                    "struct",
                    "enum",
                    "trait",
                    "match",
                    "use",
                    "mod",
                    "crate",
                    "self",
                    "Self",
                    "where",
                    "loop",
                    "move",
                    "ref",
                    "as",
                    "unsafe",
                    "async",
                    "await",
                ),
            "sql" to
                setOf(
                    "select",
                    "from",
                    "where",
                    "and",
                    "or",
                    "insert",
                    "into",
                    "values",
                    "update",
                    "set",
                    "delete",
                    "create",
                    "table",
                    "index",
                    "join",
                    "left",
                    "right",
                    "inner",
                    "on",
                    "group",
                    "by",
                    "order",
                    "limit",
                    "as",
                    "not",
                    "null",
                    "primary",
                    "key",
                    "distinct",
                    "having",
                    "count",
                ),
            "shell" to
                setOf(
                    "echo",
                    "fi",
                    "then",
                    "elif",
                    "esac",
                    "done",
                    "export",
                    "local",
                    "function",
                    "source",
                    "cd",
                    "exit",
                    "sudo",
                ),
            "c" to
                setOf(
                    "int",
                    "char",
                    "void",
                    "long",
                    "short",
                    "unsigned",
                    "struct",
                    "typedef",
                    "static",
                    "const",
                    "sizeof",
                    "include",
                    "define",
                    "auto",
                    "namespace",
                    "template",
                    "public",
                    "private",
                    "virtual",
                    "std",
                ),
            "json" to setOf(),
        )
    private val alias =
        mapOf(
            "kt" to "kotlin",
            "kts" to "kotlin",
            "javascript" to "js",
            "ts" to "js",
            "typescript" to "js",
            "jsx" to "js",
            "tsx" to "js",
            "py" to "python",
            "golang" to "go",
            "rs" to "rust",
            "sh" to "shell",
            "bash" to "shell",
            "zsh" to "shell",
            "cpp" to "c",
            "c++" to "c",
            "h" to "c",
            "cs" to "c",
            "csharp" to "c",
            "mysql" to "sql",
            "sqlite" to "sql",
        )

    fun canonical(lang: String): String? =
        lang.lowercase().trim().let { alias[it] ?: it.takeIf { l -> l in langs } }

    fun label(lang: String): String =
        when (canonical(lang)) {
            "kotlin" -> "Kotlin"
            "java" -> "Java"
            "js" -> "JavaScript"
            "python" -> "Python"
            "go" -> "Go"
            "rust" -> "Rust"
            "sql" -> "SQL"
            "shell" -> "Shell"
            "c" -> "C/C++"
            "json" -> "JSON"
            else -> lang.ifBlank { "代码" }
        }

    fun lex(code: String, lang: String): List<Span> {
        val l = canonical(lang)
        val kw = if (l == null) common else common + langs.getValue(l)
        val ci = l == "sql"
        val hashComment = l in setOf("python", "shell")
        val dashComment = l == "sql"
        val out = ArrayList<Span>()
        var i = 0
        val n = code.length
        while (i < n) {
            val c = code[i]
            when {
                c == '/' && i + 1 < n && code[i + 1] == '/' && !hashComment -> {
                    val e = code.indexOf('\n', i).let { if (it < 0) n else it }
                    out += Span(i, e, Tok.Comment)
                    i = e
                }
                c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                    val e = code.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
                    out += Span(i, e, Tok.Comment)
                    i = e
                }
                c == '#' && hashComment -> {
                    val e = code.indexOf('\n', i).let { if (it < 0) n else it }
                    out += Span(i, e, Tok.Comment)
                    i = e
                }
                c == '-' && dashComment && i + 1 < n && code[i + 1] == '-' -> {
                    val e = code.indexOf('\n', i).let { if (it < 0) n else it }
                    out += Span(i, e, Tok.Comment)
                    i = e
                }
                c == '"' || c == '\'' || c == '`' -> {
                    var j = i + 1
                    while (j < n && code[j] != c && code[j] != '\n') {
                        if (code[j] == '\\') j++
                        j++
                    }
                    val e = (j + 1).coerceAtMost(n)
                    out += Span(i, e, Tok.Str)
                    i = e
                }
                c.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit()) -> {
                    var j = i
                    while (
                        j < n && (code[j].isLetterOrDigit() || code[j] == '.' || code[j] == '_')
                    ) j++
                    out += Span(i, j, Tok.Number)
                    i = j
                }
                c.isLetter() || c == '_' -> {
                    var j = i
                    while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                    val w = code.substring(i, j)
                    val k =
                        when {
                            (if (ci) w.lowercase() else w) in kw -> Tok.Keyword
                            w.first().isUpperCase() && w.length > 1 && l != "sql" -> Tok.Type
                            else -> null
                        }
                    if (k != null) out += Span(i, j, k)
                    i = j
                }
                else -> i++
            }
        }
        return out
    }
}
