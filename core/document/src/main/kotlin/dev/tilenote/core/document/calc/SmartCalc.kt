package dev.tilenote.core.document.calc

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import java.util.Locale

/**
 * A small, dependency-free expression evaluator for the calculator sheet.
 *
 * Supports `+ - * / ^`, postfix `%` (divide by 100), parentheses, unary signs,
 * constants (`pi`, `e`, `tau`) and single-argument functions (`sqrt`, `sin`, `cos`,
 * `tan`, `ln`, `log`, `abs`, `floor`, `ceil`, `round`, `exp`, `log2`). Angles are in
 * radians. The parser is recursive descent over a token list, so malformed input returns
 * a readable error instead of throwing.
 */
object SmartCalc {
    sealed interface Result {
        data class Ok(val value: Double) : Result
        data class Error(val message: String) : Result
    }

    fun evaluate(input: String): Result {
        val text = input.trim()
            .replace('×', '*')
            .replace('÷', '/')
            .replace('−', '-')
        if (text.isEmpty()) return Result.Error("Type an expression.")
        return try {
            val parser = Parser(tokenize(text))
            val value = parser.parseExpression()
            parser.expectEnd()
            if (value.isNaN()) {
                Result.Error("That result is not a number.")
            } else if (value.isInfinite()) {
                Result.Error("That result is too large.")
            } else {
                Result.Ok(value)
            }
        } catch (error: CalcException) {
            Result.Error(error.message ?: "Check the expression.")
        } catch (_: Exception) {
            Result.Error("Check the expression.")
        }
    }

    /** Trim noise so the answer reads like a calculator display. */
    fun format(value: Double): String {
        if (value == value.toLong().toDouble() && abs(value) < 1e15) {
            return value.toLong().toString()
        }
        val magnitude = abs(value)
        return if (magnitude != 0.0 && (magnitude >= 1e12 || magnitude < 1e-6)) {
            String.format(Locale.US, "%.6e", value)
        } else {
            String.format(Locale.US, "%.10f", value)
                .trimEnd('0')
                .trimEnd('.')
        }
    }

    private class CalcException(message: String) : RuntimeException(message)

    private enum class Type { NUMBER, IDENT, OP, END }

    private data class Token(val type: Type, val text: String, val value: Double = 0.0)

    private fun tokenize(input: String): List<Token> {
        val tokens = ArrayList<Token>()
        var index = 0
        while (index < input.length) {
            val c = input[index]
            when {
                c.isWhitespace() -> index++
                c.isDigit() || c == '.' -> {
                    val start = index
                    var dots = 0
                    while (index < input.length && (input[index].isDigit() || input[index] == '.')) {
                        if (input[index] == '.' && ++dots > 1) {
                            throw CalcException("A number has two decimal points.")
                        }
                        index++
                    }
                    val literal = input.substring(start, index)
                    val parsed = literal.toDoubleOrNull()
                        ?: throw CalcException("`$literal` is not a number.")
                    tokens += Token(Type.NUMBER, literal, parsed)
                }
                c.isLetter() -> {
                    val start = index
                    while (index < input.length && (input[index].isLetterOrDigit() || input[index] == '_')) {
                        index++
                    }
                    tokens += Token(Type.IDENT, input.substring(start, index).lowercase())
                }
                c in "+-*/^%()," -> {
                    tokens += Token(Type.OP, c.toString())
                    index++
                }
                else -> throw CalcException("`$c` is not allowed here.")
            }
        }
        tokens += Token(Type.END, "")
        return tokens
    }

    private class Parser(private val tokens: List<Token>) {
        private var position = 0

        private fun peek(): Token = tokens[position]
        private fun advance(): Token = tokens[position++]
        private fun match(text: String): Boolean {
            if (peek().type == Type.OP && peek().text == text) {
                position++
                return true
            }
            return false
        }

        fun expectEnd() {
            if (peek().type != Type.END) {
                throw CalcException("Unexpected `${peek().text}`.")
            }
        }

        fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                value = when {
                    match("+") -> value + parseTerm()
                    match("-") -> value - parseTerm()
                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parsePower()
            while (true) {
                value = when {
                    match("*") -> value * parsePower()
                    match("/") -> {
                        val divisor = parsePower()
                        if (divisor == 0.0) throw CalcException("Division by zero.")
                        value / divisor
                    }
                    else -> return value
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            if (match("^")) {
                return Math.pow(base, parsePower())
            }
            return base
        }

        private fun parseUnary(): Double {
            if (match("-")) return -parseUnary()
            if (match("+")) return parseUnary()
            return parsePostfix()
        }

        private fun parsePostfix(): Double {
            var value = parsePrimary()
            while (match("%")) {
                value /= 100.0
            }
            return value
        }

        private fun parsePrimary(): Double {
            val token = advance()
            return when (token.type) {
                Type.NUMBER -> token.value
                Type.IDENT -> parseIdentifier(token.text)
                Type.OP -> {
                    if (token.text == "(") {
                        val value = parseExpression()
                        if (!match(")")) throw CalcException("Missing a closing bracket.")
                        value
                    } else {
                        throw CalcException("Unexpected `${token.text}`.")
                    }
                }
                Type.END -> throw CalcException("The expression ends too early.")
            }
        }

        private fun parseIdentifier(name: String): Double {
            if (match("(")) {
                val argument = parseExpression()
                if (!match(")")) throw CalcException("Missing a closing bracket after $name.")
                return function(name, argument)
            }
            return when (name) {
                "pi" -> Math.PI
                "e" -> Math.E
                "tau" -> Math.PI * 2.0
                else -> throw CalcException("`$name` is not a known value.")
            }
        }

        private fun function(name: String, x: Double): Double = when (name) {
            "sqrt" -> {
                if (x < 0) throw CalcException("sqrt needs a value of zero or more.")
                sqrt(x)
            }
            "cbrt" -> Math.cbrt(x)
            "sin" -> sin(x)
            "cos" -> cos(x)
            "tan" -> tan(x)
            "asin" -> asin(x)
            "acos" -> acos(x)
            "atan" -> atan(x)
            "ln" -> {
                if (x <= 0) throw CalcException("ln needs a positive value.")
                ln(x)
            }
            "log" -> {
                if (x <= 0) throw CalcException("log needs a positive value.")
                log10(x)
            }
            "log2" -> {
                if (x <= 0) throw CalcException("log2 needs a positive value.")
                ln(x) / ln(2.0)
            }
            "abs" -> abs(x)
            "floor" -> floor(x)
            "ceil" -> ceil(x)
            "round" -> round(x)
            "exp" -> exp(x)
            else -> throw CalcException("`$name` is not a known function.")
        }
    }
}
