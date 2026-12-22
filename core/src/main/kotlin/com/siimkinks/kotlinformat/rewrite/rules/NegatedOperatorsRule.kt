package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.clashesWithArrow
import com.siimkinks.kotlinformat.rewrite.codeLeafAfter
import com.siimkinks.kotlinformat.rewrite.codeLeafBefore
import com.siimkinks.kotlinformat.rewrite.hasAngleBrackets
import com.siimkinks.kotlinformat.rewrite.isClosedOnTheRight
import com.siimkinks.kotlinformat.rewrite.isListSeparator
import com.siimkinks.kotlinformat.rewrite.lineBreaksToSpaces
import com.siimkinks.kotlinformat.rewrite.wordSeparator
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtBlockStringTemplateEntry
import com.siimkinks.kotlinformat.syntax.KtContainerNode
import com.siimkinks.kotlinformat.syntax.KtContainerNodeForControlStructureBody
import com.siimkinks.kotlinformat.syntax.KtDeclarationWithBody
import com.siimkinks.kotlinformat.syntax.KtDestructuringDeclaration
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtFunctionLiteral
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtIsExpression
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.KtPrefixExpression
import com.siimkinks.kotlinformat.syntax.KtProperty
import com.siimkinks.kotlinformat.syntax.KtReturnExpression
import com.siimkinks.kotlinformat.syntax.KtSimpleNameExpression
import com.siimkinks.kotlinformat.syntax.KtValueArgument
import com.siimkinks.kotlinformat.syntax.KtWhenConditionWithExpression
import com.siimkinks.kotlinformat.syntax.KtWhenEntry
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.firstChild
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.lexer.KtTokens

internal object NegatedOperatorsRule : Rule {
  override val id = "negatedOperators"

  private val negations = mapOf(
    KtTokens.IS_KEYWORD to "!is",
    KtTokens.NOT_IS to "is",
    KtTokens.IN_KEYWORD to "!in",
    KtTokens.NOT_IN to "in",
    KtTokens.EQEQ to "!=",
    KtTokens.EXCLEQ to "==",
    KtTokens.EQEQEQ to "!==",
    KtTokens.EXCLEQEQEQ to "==="
  )

  private class Negation(
    val prefix: KtPrefixExpression,
    val inner: KtExpression,
    val operation: KtSimpleNameExpression,
    val negated: String
  )

  override fun edits(file: KtFile): List<TextEdit> {
    val matches = file
      .elementsOfType<KtPrefixExpression>()
      .mapNotNull(::negation)
    val structural = matches.flatMap { it.edits(file.text) }
    val lineBreaks = matches
      .flatMap { it.inner.lineBreaksToSpaces() }
      .distinct()
      .filter { space ->
        structural.none { it.start < space.end && space.start < it.end }
      }
    return structural + lineBreaks
  }

  private fun negation(prefix: KtPrefixExpression): Negation? {
    if (prefix.operationToken != KtTokens.EXCL) return null
    val inner = (prefix.baseExpression as? KtParenthesizedExpression)?.expression ?: return null
    val operation = when (inner) {
      is KtIsExpression -> inner.operationReference
      is KtBinaryExpression -> inner.operationReference
      else -> return null
    }
    val negated = negations[operation.referencedNameElementType] ?: return null
    val safe = prefix
          .comments()
          .isEmpty() &&
        prefix.isInSafePosition() &&
        inner.startsPlainly() &&
        inner.isClosedOnTheRight() &&
        !inner.exposesTypeArguments(prefix) &&
        !inner.endsInTypeBeforeArrow(prefix)
    return Negation(
      prefix = prefix,
      inner = inner,
      operation = operation,
      negated = negated
    )
    .takeIf { safe }
  }

  private fun Negation.edits(text: String) = listOf<TextEdit>(
    TextEdit(
      start = prefix.textRange.startOffset,
      end = inner.textRange.startOffset,
      replacement = wordSeparator(
        text = text,
        index = prefix.textRange.startOffset - 1
      )
    ),
    TextEdit(
      start = operation.textRange.startOffset,
      end = operation.textRange.endOffset,
      replacement = space(
            text = text,
            index = operation.textRange.startOffset - 1
          ) +
          negated +
          space(
            text = text,
            index = operation.textRange.endOffset
          )
    ),
    TextEdit(
      start = inner.textRange.endOffset,
      end = prefix.textRange.endOffset,
      replacement = wordSeparator(
        text = text,
        index = prefix.textRange.endOffset
      )
    )
  )

  private fun space(text: String, index: Int) = when {
    text.getOrNull(index)
      ?.isWhitespace() == true -> ""
    else -> " "
  }

  private fun KtPrefixExpression.isInSafePosition(): Boolean = when (val parent = parent) {
    is KtBinaryExpression -> when (parent.operationToken) {
      KtTokens.ANDAND,
      KtTokens.OROR -> true
      in KtTokens.ALL_ASSIGNMENTS -> parent.right == this
      else -> false
    }
    is KtContainerNodeForControlStructureBody -> parent.parent is KtIfExpression
    is KtContainerNode -> parent.elementType == KtNodeTypes.CONDITION
    is KtValueArgument -> parent.spreadElement == null
    is KtWhenConditionWithExpression -> (parent.parent?.parent as? KtWhenExpression)
      ?.let { it.subjectExpression == null && it.subjectVariable == null } == true
    is KtWhenEntry -> parent.expression == this
    is KtProperty -> parent.initializer == this
    is KtDestructuringDeclaration -> parent.initializer == this
    is KtDeclarationWithBody -> parent !is KtFunctionLiteral && parent.bodyExpression == this
    is KtReturnExpression,
    is KtBlockExpression,
    is KtParenthesizedExpression,
    is KtBlockStringTemplateEntry -> true
    else -> false
  }

  private fun KtExpression.startsPlainly(): Boolean {
    val leftEdge = generateSequence<SyntaxNode>(this) { it.firstChild }
      .toList()
    return leftEdge.none { it is KtAnnotatedExpression || it is KtLabeledExpression } &&
        leftEdge
          .last()
          .elementType != KtTokens.LBRACE
  }

  private fun KtExpression.exposesTypeArguments(
    prefix: KtPrefixExpression
  ): Boolean = hasAngleBrackets() &&
      (
        prefix
          .codeLeafBefore()
          .isListSeparator() ||
        prefix
          .codeLeafAfter()
          .isListSeparator()
      )

  private fun KtExpression.endsInTypeBeforeArrow(
    prefix: KtPrefixExpression
  ): Boolean = this is KtIsExpression &&
      typeReference?.clashesWithArrow() == true &&
      prefix
        .codeLeafAfter()
        ?.elementType == KtTokens.ARROW
}
