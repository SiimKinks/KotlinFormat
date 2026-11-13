package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.leaves
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtFile

internal object NumberLiteralCaseRule : Rule {
  override val id = "numberLiteralCase"

  private const val DIGITS = "[0-9](?:[0-9_]*[0-9])?"

  private val integer = Regex("(0[xXbB])?([0-9a-fA-F](?:[0-9a-fA-F_]*[0-9a-fA-F])?)([uU]?L?)")

  private val float = Regex("($DIGITS(?:\\.$DIGITS)?|\\.$DIGITS)(?:[eE]([+-]?$DIGITS))?([fF]?)")

  override fun edits(file: KtFile): List<TextEdit> = file.node
    .leaves()
    .mapNotNull { leaf ->
      val replacement = when (leaf.elementType) {
        KtTokens.INTEGER_LITERAL -> integer(leaf.text)
        KtTokens.FLOAT_LITERAL -> float(leaf.text)
        else -> null
      }
      replacement
        ?.takeIf { it != leaf.text }
        ?.let {
          TextEdit(
            start = leaf.startOffset,
            end = leaf.startOffset + leaf.textLength,
            replacement = it
          )
        }
    }
    .toList()

  private fun integer(text: String): String? {
    val (prefix, digits, suffix) = integer.matchEntire(text)?.destructured ?: return null
    val isValid = when (prefix.lowercase()) {
      "0x" -> true
      "0b" -> digits.all { it == '0' || it == '1' || it == '_' }
      else -> digits.all { it.isDigit() || it == '_' }
    }
    return when {
      isValid -> prefix.lowercase() + digits + suffix.replace(oldChar = 'U', newChar = 'u')
      else -> null
    }
  }

  private fun float(text: String): String? {
    val (mantissa, exponent, suffix) = float.matchEntire(text)?.destructured ?: return null
    val exponentPart = when {
      exponent.isEmpty() -> ""
      else -> "e$exponent"
    }
    return mantissa + exponentPart + suffix.lowercase()
  }
}
