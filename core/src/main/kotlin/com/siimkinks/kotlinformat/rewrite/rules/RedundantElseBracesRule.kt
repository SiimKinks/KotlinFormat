package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.codeLeafAfter
import com.siimkinks.kotlinformat.rewrite.hasAngleBrackets
import com.siimkinks.kotlinformat.rewrite.isListSeparator
import com.siimkinks.kotlinformat.rewrite.wordSeparator
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCatchClause
import org.jetbrains.kotlin.psi.KtContainerNodeForControlStructureBody
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtScript
import org.jetbrains.kotlin.psi.KtScriptInitializer
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtWhenEntry
import org.jetbrains.kotlin.psi.KtWhenExpression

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
    val following = leavesAfter.firstOrNull { it.node.elementType != KtTokens.SEMICOLON }
    val afterSemicolon = leavesAfter
      .firstOrNull()
      ?.node
      ?.elementType == KtTokens.SEMICOLON
    val elseCanAttach = following
          ?.node
          ?.elementType == KtTokens.ELSE_KEYWORD &&
        (
          afterSemicolon ||
          following
            .codeLeafAfter()
            ?.node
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
      node.comments()
        .all {
          innerRange.contains(it.textRange)
        }
    }
  }

  private fun KtIfExpression.leavesAfterUnwrapping(): Sequence<PsiElement> = generateSequence(codeLeafAfter()) {
    it.codeLeafAfter()
  }
  .filterNot { leaf ->
    leaf.node.elementType == KtTokens.RBRACE &&
        (leaf.parent as? KtBlockExpression)?.unwrappableIf() != null
  }

  private fun PsiElement.dangles(): Boolean = when (this) {
    is KtIfExpression if `else` == null -> true
    is KtBlockExpression -> unwrappableIf()
      ?.dangles() == true
    else -> lastCodeChild()
      ?.dangles() == true
  }

  private fun PsiElement.lastCodeChild(): PsiElement? = generateSequence(lastChild) { it.prevSibling }
    .firstOrNull {
      it !is PsiWhiteSpace &&
          it !is PsiComment &&
          it.node.elementType != KtTokens.SEMICOLON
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
    is KtValueArgument -> parent.getSpreadElement() == null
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
    is KtScriptInitializer -> (parent as KtExpression).isImplicitResult()
    else -> false
  }
}
