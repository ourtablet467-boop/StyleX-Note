package com.example.util

import kotlin.math.*

/**
 * Recursive-descent scientific calculator engine supporting:
 * +, -, *, /, ^, %, parentheses, constants (pi, e),
 * sin, cos, tan, asin, acos, atan, log (base 10), ln (base e), sqrt, abs.
 */
object ScientificCalculator {

    fun evaluate(expression: String, isDegrees: Boolean): Result<Double> {
        return try {
            val cleaned = expression
                .replace("×", "*")
                .replace("÷", "/")
                .replace("−", "-")
                .replace("π", "pi")
                .replace("√", "sqrt")
                .trim()
            if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Empty expression"))
            val parser = Parser(cleaned, isDegrees)
            val value = parser.parseExpression()
            parser.skipWhitespace()
            if (parser.pos < cleaned.length) {
                Result.failure(IllegalArgumentException("Unexpected character '${cleaned[parser.pos]}'"))
            } else if (value.isNaN() || value.isInfinite()) {
                Result.failure(ArithmeticException("Undefined result"))
            } else {
                Result.success(value)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatResult(value: Double): String {
        if (value == value.toLong().toDouble() && abs(value) < 1e12) {
            return value.toLong().toString()
        }
        val rounded = (value * 1e9).roundToLong() / 1e9
        return rounded.toString().trimEnd('0').trimEnd('.')
    }

    private class Parser(private val src: String, private val isDegrees: Boolean) {
        var pos = 0

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun eat(ch: Char): Boolean {
            skipWhitespace()
            if (pos < src.length && src[pos] == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+') -> x += parseTerm()
                    eat('-') -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                when {
                    eat('*') -> x *= parsePower()
                    eat('/') -> {
                        val divisor = parsePower()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        x /= divisor
                    }
                    eat('%') -> x %= parsePower()
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (eat('^')) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            if (eat('+')) return parseUnary()
            if (eat('-')) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (eat('(')) {
                val x = parseExpression()
                if (!eat(')')) throw IllegalArgumentException("Missing ')'")
                return x
            }
            if (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) {
                val start = pos
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                return src.substring(start, pos).toDouble()
            }
            if (pos < src.length && src[pos].isLetter()) {
                val start = pos
                while (pos < src.length && src[pos].isLetter()) pos++
                val name = src.substring(start, pos).lowercase()
                return when (name) {
                    "pi" -> PI
                    "e" -> E
                    else -> {
                        if (!eat('(')) throw IllegalArgumentException("Expected '(' after $name")
                        val arg = parseExpression()
                        if (!eat(')')) throw IllegalArgumentException("Missing ')' after $name")
                        val radArg = if (isDegrees) Math.toRadians(arg) else arg
                        when (name) {
                            "sin" -> sin(radArg)
                            "cos" -> cos(radArg)
                            "tan" -> tan(radArg)
                            "asin" -> if (isDegrees) Math.toDegrees(asin(arg)) else asin(arg)
                            "acos" -> if (isDegrees) Math.toDegrees(acos(arg)) else acos(arg)
                            "atan" -> if (isDegrees) Math.toDegrees(atan(arg)) else atan(arg)
                            "log" -> log10(arg)
                            "ln" -> ln(arg)
                            "sqrt" -> sqrt(arg)
                            "abs" -> abs(arg)
                            else -> throw IllegalArgumentException("Unknown function: $name")
                        }
                    }
                }
            }
            throw IllegalArgumentException("Unexpected expression")
        }
    }
}
