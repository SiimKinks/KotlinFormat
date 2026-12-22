package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.forEachInPreOrder
import org.jetbrains.kotlin.lexer.KtTokens

internal object NumberLiteralCaseRule : Rule {
  override val id = "numberLiteralCase"

  private const val DIGITS = "[0-9](?:[0-9_]*[0-9])?"

  private val integer = Regex("(0[xXbB])?([0-9a-fA-F](?:[0-9a-fA-F_]*[0-9a-fA-F])?)([uU]?L?)")

  private val float = Regex("($DIGITS(?:\\.$DIGITS)?|\\.$DIGITS)(?:[eE]([+-]?$DIGITS))?([fF]?)")

  override fun edits(file: KtFile): List<TextEdit> {
    val edits = mutableListOf<TextEdit>()
    file.forEachInPreOrder { node ->
      val replacement = when (node.elementType) {
        KtTokens.INTEGER_LITERAL -> integer(node.text)
        KtTokens.FLOAT_LITERAL -> float(node.text)
        else -> null
      }
      if (replacement != null && replacement != node.text) {
        edits += TextEdit(
          start = node.startOffset,
          end = node.startOffset + node.textLength,
          replacement = replacement
        )
      }
    }
    return edits
  }

  private fun integer(text: String): String? {
    val (prefix, digits, suffix) = integer
      .matchEntire(text)
      ?.destructured
      ?: return null
    val isValid = when (prefix.lowercase()) {
      "0x" -> true
      "0b" -> digits.all { it == '0' || it == '1' || it == '_' }
      else -> digits.all { it.isDigit() || it == '_' }
    }
    return when {
      isValid -> prefix.lowercase() +
          digits +
          suffix.replace(
            oldChar = 'U',
            newChar = 'u'
          )
      else -> null
    }
  }

  private fun float(text: String): String? {
    val (mantissa, exponent, suffix) = float
      .matchEntire(text)
      ?.destructured
      ?: return null
    val exponentPart = when {
      exponent.isEmpty() -> ""
      else -> "e$exponent"
    }
    return mantissa + exponentPart + suffix.lowercase()
  }
}
