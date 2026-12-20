package com.example.ai

import kotlin.math.abs
import kotlin.math.floor

/**
 * Deterministic, 100% offline safe arithmetic evaluator for exact results on-device.
 * Supports +, -, *, /, %, parentheses, ×, ÷, and common percentage forms ("18% of 2500", "2400 + 18%", "12500 - 15%").
 * Never invokes scripting engines or shell commands.
 */
object LocalMathHelper {

  private val directExprRegex = Regex(
    """^\s*(?:what\s+is|calculate|calc|compute|solve|eval)?\s*([\d\s+\-*/().,×÷%]+(?:\s*%\s*of\s*[\d.,]+)?)\s*(?:\?|evvalavu|evlo|enna|=)?\s*$""",
    RegexOption.IGNORE_CASE
  )

  private val pctOfRegex = Regex(
    """(\d+(?:\.\d+)?)\s*%\s*of\s*([\d,]+(?:\.\d+)?)""",
    RegexOption.IGNORE_CASE
  )

  private val addSubPctRegex = Regex(
    """(\d+(?:\.\d+)?)\s*([+\-])\s*(\d+(?:\.\d+)?)\s*%"""
  )

  private val standalonePctRegex = Regex(
    """(\d+(?:\.\d+)?)\s*%"""
  )

  private val dateLikeRegex = Regex("""\b\d{4}-\d{2}-\d{2}\b""")
  private val phoneLikeRegex = Regex("""^\+?\d[\d\s\-]{8,}$""")

  data class MathResult(
    val expression: String,
    val value: Double,
    val formatted: String
  )

  fun tryExtractAndEvaluate(rawInput: String): MathResult? {
    val clean = rawInput.trim()
    if (clean.isEmpty()) return null
    if (!clean.any { it in charArrayOf('+', '-', '*', '/', '×', '÷', '%') }) return null
    if (dateLikeRegex.containsMatchIn(clean) || phoneLikeRegex.matches(clean)) return null

    val expr = pctOfRegex.find(clean)?.value
      ?: directExprRegex.matchEntire(clean)?.groupValues?.get(1)?.trim()
      ?: return null

    if (expr.count { it.isDigit() } < 2) return null
    return runCatching { evaluate(expr) }.getOrNull()
  }

  fun evaluate(rawExpression: String): MathResult {
    val normalized = normalize(rawExpression)
    val parser = ExprParser(normalized)
    val value = parser.parseExpression()
    parser.skipWhitespace()
    require(parser.isAtEnd()) { "Unexpected trailing characters in math expression" }
    require(value.isFinite()) { "Result is not finite" }
    return MathResult(
      expression = rawExpression.trim(),
      value = value,
      formatted = formatNumber(value)
    )
  }

  private fun normalize(expr: String): String {
    var s = expr.trim()
      .replace("×", "*")
      .replace("÷", "/")
      .replace("−", "-")
      .replace(",", "")
    s = pctOfRegex.replace(s) { m ->
      val pct = m.groupValues[1]
      val base = m.groupValues[2]
      "(($pct/100)*$base)"
    }
    s = addSubPctRegex.replace(s) { m ->
      val base = m.groupValues[1]
      val op = m.groupValues[2]
      val pct = m.groupValues[3]
      "($base$op($base*$pct/100))"
    }
    s = standalonePctRegex.replace(s) { m ->
      "(${m.groupValues[1]}/100)"
    }
    return s
  }

  private fun formatNumber(value: Double): String {
    return if (abs(value - floor(value)) < 1e-9 && abs(value) < 1e15) {
      value.toLong().toString()
    } else {
      val rounded = String.format(java.util.Locale.US, "%.4f", value)
      rounded.trimEnd('0').trimEnd('.')
    }
  }

  private class ExprParser(private val input: String) {
    private var pos = 0

    fun isAtEnd(): Boolean = pos >= input.length

    fun skipWhitespace() {
      while (pos < input.length && input[pos].isWhitespace()) pos++
    }

    fun parseExpression(): Double {
      var result = parseTerm()
      while (true) {
        skipWhitespace()
        when {
          match('+') -> result += parseTerm()
          match('-') -> result -= parseTerm()
          else -> return result
        }
      }
    }

    private fun parseTerm(): Double {
      var result = parseUnary()
      while (true) {
        skipWhitespace()
        when {
          match('*') -> result *= parseUnary()
          match('/') -> {
            val divisor = parseUnary()
            require(divisor != 0.0) { "Division by zero" }
            result /= divisor
          }
          match('%') -> {
            val divisor = parseUnary()
            require(divisor != 0.0) { "Division by zero" }
            result %= divisor
          }
          else -> return result
        }
      }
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
        val inner = parseExpression()
        skipWhitespace()
        require(match(')')) { "Missing closing parenthesis" }
        return inner
      }
      val start = pos
      while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
      require(pos > start) { "Expected number at position $pos" }
      return input.substring(start, pos).toDouble()
    }

    private fun match(ch: Char): Boolean {
      if (pos < input.length && input[pos] == ch) {
        pos++
        return true
      }
      return false
    }
  }
}
