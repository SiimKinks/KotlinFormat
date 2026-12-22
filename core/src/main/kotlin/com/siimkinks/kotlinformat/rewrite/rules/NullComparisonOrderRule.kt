package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.codeLeafAfter
import com.siimkinks.kotlinformat.rewrite.codeLeafBefore
import com.siimkinks.kotlinformat.rewrite.hasAngleBrackets
import com.siimkinks.kotlinformat.rewrite.isClosedOnTheRight
import com.siimkinks.kotlinformat.rewrite.isListSeparator
import com.siimkinks.kotlinformat.rewrite.wordSeparator
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtConstantExpression
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.firstChild
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.tree.TokenSet
import org.jetbrains.kotlin.lexer.KtTokens

internal object NullComparisonOrderRule : Rule {
  override val id = "nullComparisonOrder"

  private val equalities = TokenSet.create(
    KtTokens.EQEQ,
    KtTokens.EXCLEQ,
    KtTokens.EQEQEQ,
    KtTokens.EXCLEQEQEQ
  )

  private val nullLikeStarts = TokenSet.create(
    KtTokens.IDENTIFIER,
    KtTokens.THIS_KEYWORD,
    KtTokens.SUPER_KEYWORD,
    KtTokens.TRUE_KEYWORD,
    KtTokens.FALSE_KEYWORD,
    KtTokens.INTEGER_LITERAL,
    KtTokens.FLOAT_LITERAL,
    KtTokens.CHARACTER_LITERAL,
    KtTokens.OPEN_QUOTE,
    KtTokens.WHEN_KEYWORD,
    KtTokens.OBJECT_KEYWORD,
    KtTokens.TRY_KEYWORD
  )

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtBinaryExpression>()
    .flatMap {
      edits(
        comparison = it,
        text = file.text
      )
    }

  private fun edits(
    comparison: KtBinaryExpression,
    text: String
  ): List<TextEdit> {
    if (
      comparison.operationToken !in equalities ||
      comparison.left?.isNullLiteral() != true
    ) {
      return emptyList()
    }
    val operand = comparison
      .right
      ?.takeUnless { it.isNullLiteral() }
      ?: return emptyList()
    val exposesTypeArguments = operand.hasAngleBrackets() &&
        (
          comparison
            .codeLeafBefore()
            .isListSeparator() ||
          comparison
            .codeLeafAfter()
            .isListSeparator()
        )
    val safe = comparison
          .comments()
          .isEmpty() &&
        operand.startsLikeNull() &&
        operand.isClosedOnTheRight() &&
        !exposesTypeArguments
    if (!safe) return emptyList()
    return listOf(
      TextEdit(
        start = comparison.textRange.startOffset,
        end = operand.textRange.startOffset,
        replacement = wordSeparator(
          text = text,
          index = comparison.textRange.startOffset - 1
        )
      ),
      TextEdit(
        start = operand.textRange.endOffset,
        end = operand.textRange.endOffset,
        replacement = " ${comparison.operationReference.text} null" +
            wordSeparator(
              text = text,
              index = operand.textRange.endOffset
            )
      )
    )
  }

  private fun KtExpression.isNullLiteral() = this is KtConstantExpression && elementType == KtNodeTypes.NULL

  private fun KtExpression.startsLikeNull(): Boolean {
    val leftEdge = generateSequence<SyntaxNode>(this) { it.firstChild }
      .toList()
    return leftEdge.none { it is KtAnnotatedExpression || it is KtLabeledExpression } &&
        leftEdge
          .last()
          .elementType in nullLikeStarts
  }
}
