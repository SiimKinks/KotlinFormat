package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.codeLeafAfter
import com.siimkinks.kotlinformat.rewrite.hasAngleBrackets
import com.siimkinks.kotlinformat.rewrite.isListSeparator
import com.siimkinks.kotlinformat.rewrite.wordSeparator
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtCatchClause
import com.siimkinks.kotlinformat.syntax.KtContainerNodeForControlStructureBody
import com.siimkinks.kotlinformat.syntax.KtDeclarationWithBody
import com.siimkinks.kotlinformat.syntax.KtDestructuringDeclaration
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtFunctionLiteral
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.KtProperty
import com.siimkinks.kotlinformat.syntax.KtReturnExpression
import com.siimkinks.kotlinformat.syntax.KtScript
import com.siimkinks.kotlinformat.syntax.KtScriptInitializer
import com.siimkinks.kotlinformat.syntax.KtTryExpression
import com.siimkinks.kotlinformat.syntax.KtValueArgument
import com.siimkinks.kotlinformat.syntax.KtWhenEntry
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import org.jetbrains.kotlin.lexer.KtTokens

internal object RedundantElseBracesRule : Rule {
  override val id = "redundantElseBraces"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtIfExpression>()
    .flatMap {
      edits(
        outer = it,
        text = file.text
      )
    }

  private fun edits(
    outer: KtIfExpression,
    text: String
  ): List<TextEdit> {
    val block = outer.`else` as? KtBlockExpression ?: return emptyList()
    val inner = block
      .unwrappableIf()
      ?: return emptyList()
    val leavesAfter = outer.leavesAfterUnwrapping()
    val following = leavesAfter.firstOrNull { it.elementType != KtTokens.SEMICOLON }
    val afterSemicolon = leavesAfter
      .firstOrNull()
      ?.elementType == KtTokens.SEMICOLON
    val elseCanAttach =
        following?.elementType == KtTokens.ELSE_KEYWORD &&
        (
          afterSemicolon ||
          following
            .codeLeafAfter()
            ?.elementType != KtTokens.ARROW
        )
    val safe = outer.isInSafePosition() &&
        !(elseCanAttach && inner.dangles()) &&
        (inner.isExhaustive() || !outer.isImplicitResult()) &&
        !(inner.hasAngleBrackets() && following.isListSeparator())
    if (!safe) return emptyList()
    return listOf(
      TextEdit(
        start = block.textRange.startOffset,
        end = inner.textRange.startOffset,
        replacement = wordSeparator(
          text = text,
          index = block.textRange.startOffset - 1
        )
      ),
      TextEdit(
        start = inner.textRange.endOffset,
        end = block.textRange.endOffset,
        replacement = wordSeparator(
          text = text,
          index = block.textRange.endOffset
        )
      )
    )
  }

  private fun KtBlockExpression.unwrappableIf(): KtIfExpression? {
    val parent = parent as? KtContainerNodeForControlStructureBody ?: return null
    if (
      (parent.parent as? KtIfExpression)?.`else` != this ||
      lBrace == null ||
      rBrace == null
    ) {
      return null
    }
    val inner = statements
      .singleOrNull() as? KtIfExpression
      ?: return null
    val innerRange = inner.textRange
    return inner.takeIf {
      comments().all {
        innerRange.contains(it.textRange)
      }
    }
  }

  private fun KtIfExpression.leavesAfterUnwrapping(): Sequence<SyntaxNode> = generateSequence(codeLeafAfter()) {
    it.codeLeafAfter()
  }
  .filterNot { leaf ->
    leaf.elementType == KtTokens.RBRACE &&
        (leaf.parent as? KtBlockExpression)?.unwrappableIf() != null
  }

  private fun SyntaxNode.dangles(): Boolean = when (this) {
    is KtIfExpression if `else` == null -> true
    is KtBlockExpression -> unwrappableIf()
      ?.dangles() == true
    else -> lastCodeChild()
      ?.dangles() == true
  }

  private fun SyntaxNode.lastCodeChild(): SyntaxNode? = generateSequence(lastChild) { it.prevSibling }
    .firstOrNull {
      it !is WhiteSpace &&
          it !is Comment &&
          it.elementType != KtTokens.SEMICOLON
    }

  private fun KtIfExpression.isExhaustive(): Boolean = when (val branch = `else`?.unlabeled()) {
    null -> false
    is KtIfExpression -> branch.isExhaustive()
    is KtBlockExpression -> branch
      .unwrappableIf()
      ?.isExhaustive()
      ?: true
    else -> true
  }

  private fun KtExpression.unlabeled(): KtExpression? = when (this) {
    is KtAnnotatedExpression -> baseExpression?.unlabeled()
    is KtLabeledExpression -> baseExpression?.unlabeled()
    else -> this
  }

  private fun KtIfExpression.isInSafePosition(): Boolean = when (val parent = parent) {
    is KtBinaryExpression -> parent.operationToken in KtTokens.ALL_ASSIGNMENTS &&
        parent.right == this
    is KtValueArgument -> parent.spreadElement == null
    is KtWhenEntry -> parent.expression == this
    is KtProperty -> parent.initializer == this
    is KtDestructuringDeclaration -> parent.initializer == this
    is KtDeclarationWithBody -> parent !is KtFunctionLiteral && parent.bodyExpression == this
    is KtBlockExpression,
    is KtContainerNodeForControlStructureBody,
    is KtReturnExpression,
    is KtParenthesizedExpression -> true
    else -> false
  }

  private fun KtExpression.isImplicitResult(): Boolean = when (val parent = parent) {
    is KtBlockExpression -> parent.statements.lastOrNull() == this &&
        when (val owner = parent.parent) {
          is KtFunctionLiteral,
          is KtScript -> true
          is KtTryExpression -> owner.isImplicitResult()
          is KtCatchClause -> (owner.parent as KtTryExpression).isImplicitResult()
          else -> parent.isImplicitResult()
        }
    is KtContainerNodeForControlStructureBody -> (parent.parent as? KtIfExpression)?.isImplicitResult() == true
    is KtWhenEntry -> parent.expression == this &&
        (parent.parent as KtWhenExpression).isImplicitResult()
    is KtParenthesizedExpression,
    is KtLabeledExpression,
    is KtAnnotatedExpression,
    is KtScriptInitializer -> parent.isImplicitResult()
    else -> false
  }
}
