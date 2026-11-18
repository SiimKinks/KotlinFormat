package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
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
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtBlockStringTemplateEntry
import org.jetbrains.kotlin.psi.KtContainerNode
import org.jetbrains.kotlin.psi.KtContainerNodeForControlStructureBody
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtSimpleNameExpression
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenEntry
import org.jetbrains.kotlin.psi.KtWhenExpression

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
      .flatMap {
        it.inner
          .node
          .lineBreaksToSpaces()
      }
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
    val negated = negations[operation.getReferencedNameElementType()] ?: return null
    val safe = prefix
          .node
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
    is KtContainerNode -> parent.node.elementType == KtNodeTypes.CONDITION
    is KtValueArgument -> parent.getSpreadElement() == null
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
    val leftEdge = generateSequence<PsiElement>(this) { it.firstChild }
      .toList()
    return leftEdge.none { it is KtAnnotatedExpression || it is KtLabeledExpression } &&
        leftEdge
          .last()
          .node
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
        ?.node
        ?.elementType == KtTokens.ARROW
}
