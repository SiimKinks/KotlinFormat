package com.siimkinks.kotlinformat

import com.siimkinks.kotlinformat.layout.Fallback
import org.jetbrains.kotlin.lexer.KotlinLexer
import org.jetbrains.kotlin.lexer.KtTokens
import kotlin.random.Random

/**
 * Rewrites whitespace tokens that do not overlap [fallbacks] or [anchoredComments] without changing meaning: spaces
 * stay non-empty, line breaks stay line breaks and blank lines stay blank lines. The indentation of the line an
 * anchored comment starts on is part of the comment, so it stays.
 */
internal fun perturbWhitespace(
  source: String,
  fallbacks: List<Fallback>,
  anchoredComments: List<IntRange>,
  random: Random
): String = buildString {
  val lexer = KotlinLexer()
  lexer.start(source)
  while (lexer.tokenType != null) {
    val start = lexer.tokenStart
    val end = lexer.tokenEnd
    val token = source.substring(start, end)
    val kept = fallbacks.any { start < it.end && end > it.start } ||
        anchoredComments.any { start <= it.last && end > it.first }
    when {
      lexer.tokenType != KtTokens.WHITE_SPACE || kept -> append(token)
      else -> append(
        perturbed(
          whitespace = token,
          random = random
        )
      )
    }
    lexer.advance()
  }
}

private fun perturbed(
  whitespace: String,
  random: Random
): String {
  val newlines = whitespace.count { it == '\n' }
  val spaces = { range: IntRange ->
    " ".repeat(random.nextInt(range.first, range.last + 1))
  }
  return when (newlines) {
    0 -> spaces(1 .. 3)
    1 -> spaces(0 .. 2) + "\n" + spaces(0 .. 8)
    else -> spaces(0 .. 2) + "\n".repeat(random.nextInt(2, 4)) + spaces(0 .. 8)
  }
}
