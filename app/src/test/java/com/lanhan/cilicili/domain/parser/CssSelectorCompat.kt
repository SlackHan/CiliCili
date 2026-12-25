package com.lanhan.cilicili.domain.parser

/**
 * Cross-platform CSS dialect guard used by unit tests.
 *
 * Jsoup accepts complex selectors inside `:has()`, while soupsieve rejects combinators
 * between compounds. A single leading relative combinator (`:has(> a)`) stays allowed.
 */
internal object CssSelectorCompat {
    private val CSS_ATTR_SUFFIX = Regex("^[a-zA-Z0-9_-]+$")

    fun isCssExpr(expr: String): Boolean =
        expr.trimStart().startsWith("css:", ignoreCase = true)

    fun parseCssSpec(expr: String): Pair<String, String?> {
        val trimmed = expr.trimStart()
        val body = if (trimmed.startsWith("css:", ignoreCase = true)) {
            trimmed.substring(4).trim()
        } else {
            trimmed
        }
        if (body.isEmpty()) return "" to null
        if (body.startsWith("@")) {
            val attr = body.substring(1).trim()
            if (CSS_ATTR_SUFFIX.matches(attr)) return "" to attr
        }
        val atIdx = body.lastIndexOf('@')
        if (atIdx > 0) {
            val prefix = body.substring(0, atIdx).trim()
            val suffix = body.substring(atIdx + 1).trim()
            val hasUnclosedBracket = prefix.lastIndexOf('[') > prefix.lastIndexOf(']')
            if (prefix.isNotEmpty() && !hasUnclosedBracket && CSS_ATTR_SUFFIX.matches(suffix)) {
                return prefix to suffix
            }
        }
        return body to null
    }

    fun hasIllegalHasCombinator(selector: String): Boolean {
        var index = 0
        while (index < selector.length) {
            val hasIdx = indexOfHasPseudo(selector, index) ?: return false
            val openIdx = hasIdx + 4
            if (openIdx >= selector.length || selector[openIdx] != '(') {
                index = hasIdx + 4
                continue
            }
            val closeIdx = matchingParen(selector, openIdx) ?: return true
            val inner = selector.substring(openIdx + 1, closeIdx)
            if (innerHasComplexCombinator(inner) || hasIllegalHasCombinator(inner)) {
                return true
            }
            index = closeIdx + 1
        }
        return false
    }

    private fun indexOfHasPseudo(selector: String, from: Int): Int? {
        var i = from
        while (i < selector.length) {
            val ch = selector[i]
            if (ch == '"' || ch == '\'') {
                i = skipQuoted(selector, i)
                continue
            }
            if (ch == ':' && selector.regionMatches(i, ":has", 0, 4, ignoreCase = true)) {
                val after = i + 4
                if (after >= selector.length || !selector[after].isLetterOrDigit()) {
                    return i
                }
            }
            i += 1
        }
        return null
    }

    private fun matchingParen(selector: String, openIdx: Int): Int? {
        var depth = 0
        var i = openIdx
        while (i < selector.length) {
            val ch = selector[i]
            if (ch == '"' || ch == '\'') {
                i = skipQuoted(selector, i)
                continue
            }
            when (ch) {
                '(' -> depth += 1
                ')' -> {
                    depth -= 1
                    if (depth == 0) return i
                }
            }
            i += 1
        }
        return null
    }

    private fun skipQuoted(selector: String, quoteIdx: Int): Int {
        val quote = selector[quoteIdx]
        var i = quoteIdx + 1
        while (i < selector.length) {
            if (selector[i] == '\\' && i + 1 < selector.length) {
                i += 2
                continue
            }
            if (selector[i] == quote) return i + 1
            i += 1
        }
        return selector.length
    }

    private fun innerHasComplexCombinator(inner: String): Boolean {
        val stripped = stripQuoted(inner).trim()
        if (stripped.isEmpty()) return false
        var body = stripped
        val first = body.first()
        if (first == '>' || first == '+' || first == '~') {
            body = body.substring(1).trim()
        }
        var bracketDepth = 0
        var seenToken = false
        var pendingWhitespace = false
        for (ch in body) {
            when (ch) {
                '[' -> {
                    bracketDepth += 1
                    seenToken = true
                    pendingWhitespace = false
                }
                ']' -> {
                    if (bracketDepth > 0) bracketDepth -= 1
                    seenToken = true
                    pendingWhitespace = false
                }
                '>', '+', '~' -> if (bracketDepth == 0) return true
                else -> {
                    if (ch.isWhitespace()) {
                        if (bracketDepth == 0 && seenToken) pendingWhitespace = true
                    } else {
                        if (pendingWhitespace && bracketDepth == 0) return true
                        seenToken = true
                        pendingWhitespace = false
                    }
                }
            }
        }
        return false
    }

    private fun stripQuoted(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '"' || ch == '\'') {
                i = skipQuoted(value, i)
                out.append("\"\"")
            } else {
                out.append(ch)
                i += 1
            }
        }
        return out.toString()
    }
}
