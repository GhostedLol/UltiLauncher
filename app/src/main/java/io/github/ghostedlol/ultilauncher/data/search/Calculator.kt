package io.github.ghostedlol.ultilauncher.data.search

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.pow

/**
 * Instant answers for maths typed into search: `12*(3+4)`, `2^10`, `15% of 80`, `-3.5/2`, `200 + 15%`.
 * Returns null for anything that isn't clearly a sum, so normal searches never show a result.
 */
object Calculator {

    /** The formatted answer, or null when [input] isn't an expression worth answering. */
    fun evaluate(input: String): String? {
        val text = normalise(input)
        if (text.isEmpty() || text.length > 120) return null
        // Must hold a digit and an operator between two operands; a lone number isn't a sum.
        if (text.none { it.isDigit() }) return null
        if (!looksLikeMaths(text)) return null
        val value = runCatching { Parser(text).parseAll() }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return format(value)
    }

    private fun normalise(input: String): String = input.trim()
        .lowercase()
        .replace('×', '*').replace('x', '*').replace('÷', '/').replace('−', '-').replace(",", "")
        .replace(Regex("\\s*%\\s*of\\s*"), "%of")
        .replace(" ", "")
        .removeSuffix("=")

    private fun looksLikeMaths(text: String): Boolean {
        if (!text.all { it.isDigit() || it in ".+-*/^()%" || text.contains("%of") && it in "of" }) return false
        // At least one binary operator after an operand, or a percentage.
        return Regex("[\\d).%][+\\-*/^]|%of|\\d%").containsMatchIn(text)
    }

    fun format(value: Double): String {
        if (value == 0.0) return "0"
        val bd = BigDecimal(value).round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros()
        val plain = if (bd.abs() >= BigDecimal("1e12") || (bd.abs() < BigDecimal("1e-6"))) bd.toString() else bd.toPlainString()
        return plain
    }

    /** Recursive descent: sum := term (± term)*; term := power (*,/ power)*; power := unary (^ power)?. */
    private class Parser(private val s: String) {
        private var i = 0

        fun parseAll(): Double {
            val v = sum()
            require(i == s.length)
            return v
        }

        private fun peek(): Char? = s.getOrNull(i)

        private fun sum(): Double {
            var v = term()
            while (true) {
                val op = peek()
                if (op != '+' && op != '-') return v
                i++
                val rhs = term()
                // "200+15%" means 200 plus 15% of 200.
                v = if (lastWasPercent) {
                    if (op == '+') v + v * rhs else v - v * rhs
                } else if (op == '+') v + rhs else v - rhs
                lastWasPercent = false
            }
        }

        private var lastWasPercent = false

        private fun term(): Double {
            var v = power()
            while (true) {
                when (peek()) {
                    '*' -> { i++; v *= power(); lastWasPercent = false }
                    '/' -> {
                        i++
                        val d = power()
                        require(d != 0.0)
                        v /= d
                        lastWasPercent = false
                    }
                    else -> return v
                }
            }
        }

        private fun power(): Double {
            val base = unary()
            if (peek() == '^') {
                i++
                lastWasPercent = false
                return base.pow(power())
            }
            return base
        }

        private fun unary(): Double = when (peek()) {
            '-' -> { i++; -unary() }
            '+' -> { i++; unary() }
            else -> postfix()
        }

        private fun postfix(): Double {
            var v = primary()
            lastWasPercent = false
            if (peek() == '%') {
                i++
                if (s.startsWith("of", i)) {
                    i += 2
                    v = v / 100.0 * unary()
                } else {
                    v /= 100.0
                    lastWasPercent = true
                }
            }
            return v
        }

        private fun primary(): Double {
            if (peek() == '(') {
                i++
                val v = sum()
                require(peek() == ')')
                i++
                return v
            }
            val start = i
            while (peek()?.let { it.isDigit() || it == '.' } == true) i++
            require(i > start)
            return s.substring(start, i).toDouble()
        }
    }
}
