// Required Notice: Copyright (c) 2026 Pruthvi Patole (DeVenLucaz) — DosCom-Vernux v1.0.0 (https://github.com/DeVenLucaz/DosCom)
// Licensed under the PolyForm Noncommercial License 1.0.0 (see LICENSE-AI-CORE.md).
package com.devenlucaz.doscom.vernux

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.regex.Pattern

/**
 * Deterministic pure-Kotlin arithmetic evaluator for offline math commands.
 * Supports +, -, *, /, ^, %, parentheses, unary +/-, and "X% of Y".
 */
object OfflineMathEvaluator {

    private val PERCENT_OF_PATTERN = Pattern.compile(
        """^\s*(-?\d+(?:\.\d+)?)\s*%\s*of\s*(-?\d+(?:\.\d+)?)\s*$""",
        Pattern.CASE_INSENSITIVE
    )

    private val EXPR_CLEAN_RE = Regex("""[0-9+\-*/^%().\s×÷xX]""")

    /**
     * Extracts and evaluates an arithmetic expression embedded in a user query.
     * Returns formatted result string (e.g. "120" or "3.75") or null if no valid math expression exists.
     */
    fun extractAndEvaluate(rawQuery: String): Pair<String, String>? {
        val cleaned = rawQuery.trim()
            .replace("?", "")
            .replace(",", "")
            .replace(Regex("""^(?:calculate|calc|compute|solve|evaluate|math|what\s+is|what's|how\s+much\s+is)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\bplus\b""", RegexOption.IGNORE_CASE), "+")
            .replace(Regex("""\bminus\b""", RegexOption.IGNORE_CASE), "-")
            .replace(Regex("""\btimes\b|\bmultiplied\s+by\b""", RegexOption.IGNORE_CASE), "*")
            .replace(Regex("""\bdivided\s+by\b|\bover\b""", RegexOption.IGNORE_CASE), "/")
            .replace("×", "*")
            .replace("÷", "/")
            .trim()

        if (cleaned.isEmpty()) return null

        val percentMatch = PERCENT_OF_PATTERN.matcher(cleaned)
        if (percentMatch.matches()) {
            val pct = percentMatch.group(1)?.toDoubleOrNull() ?: return null
            val base = percentMatch.group(2)?.toDoubleOrNull() ?: return null
            val value = (pct / 100.0) * base
            if (!value.isFinite()) return null
            return "$pct% of ${formatNumber(base)}" to formatNumber(value)
        }

        // Normalize lowercase 'x' only when used between numbers/parens (e.g. "12x5")
        val normalized = cleaned.replace(Regex("""(?<=[\d)])\s*[xX]\s*(?=[\d(])"""), " * ")

        // Require at least one digit and one operator, and only safe expression chars
        if (!normalized.any { it.isDigit() }) return null
        if (!normalized.any { it in "+-*/^%" }) return null
        if (normalized.any { !EXPR_CLEAN_RE.matches(it.toString()) }) return null
        if (normalized.any { it == 'x' || it == 'X' }) return null

        val value = evaluate(normalized) ?: return null
        return normalized.replace(Regex("""\s+"""), " ").trim() to formatNumber(value)
    }

    /**
     * Evaluates a clean math expression string, or returns null on syntax error / divide-by-zero.
     */
    fun evaluate(expression: String): Double? {
        return try {
            val parser = Parser(expression)
            val result = parser.parseExpression()
            parser.skipWhitespace()
            if (!parser.isAtEnd() || !result.isFinite()) null else result
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "undefined"
        val bd = BigDecimal.valueOf(value)
            .round(MathContext(10, RoundingMode.HALF_UP))
            .stripTrailingZeros()
        val normalized = if (bd.compareTo(BigDecimal.ZERO) == 0) BigDecimal.ZERO else bd
        return normalized.toPlainString()
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                skipWhitespace()
                left = when {
                    match('+') -> left + parseTerm()
                    match('-') -> left - parseTerm()
                    else -> return left
                }
            }
        }

        private fun parseTerm(): Double {
            var left = parsePower()
            while (true) {
                skipWhitespace()
                left = when {
                    match('*') -> left * parsePower()
                    match('/') -> {
                        val right = parsePower()
                        if (right == 0.0) throw ArithmeticException("Division by zero")
                        left / right
                    }
                    match('%') -> {
                        val right = parsePower()
                        if (right == 0.0) throw ArithmeticException("Modulo by zero")
                        left % right
                    }
                    else -> return left
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            skipWhitespace()
            if (match('^')) {
                val exp = parsePower() // right-associative
                return Math.pow(base, exp)
            }
            return base
        }

        private fun parseUnary(): Double {
            skipWhitespace()
            if (match('+')) return parseUnary()
            if (match('-')) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (match('(')) {
                val value = parseExpression()
                skipWhitespace()
                if (!match(')')) throw IllegalArgumentException("Missing closing parenthesis")
                return value
            }
            val start = pos
            var seenDot = false
            while (pos < src.length && (src[pos].isDigit() || (src[pos] == '.' && !seenDot))) {
                if (src[pos] == '.') seenDot = true
                pos++
            }
            if (start == pos) throw IllegalArgumentException("Expected number")
            return src.substring(start, pos).toDoubleOrNull()
                ?: throw IllegalArgumentException("Invalid number")
        }

        private fun match(ch: Char): Boolean {
            if (pos < src.length && src[pos] == ch) {
                pos++
                return true
            }
            return false
        }
    }
}
