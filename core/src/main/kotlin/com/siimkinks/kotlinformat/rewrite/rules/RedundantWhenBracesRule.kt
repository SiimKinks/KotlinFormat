package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtClassInitializer
import org.jetbrains.kotlin.psi.KtContainerNodeForControlStructureBody
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtLoopExpression
import org.jetbrains.kotlin.psi.KtWhenEntry
import org.jetbrains.kotlin.psi.KtWhenExpression

internal object RedundantWhenBracesRule : Rule {
  override val id = "redundantWhenBraces"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtWhenEntry>()
    .flatMap(::edits)

  private fun edits(entry: KtWhenEntry): List<TextEdit> {
    val block = entry.expression as? KtBlockExpression ?: return emptyList()
    val statement = block
      .statements
      .singleOrNull()
      ?: return emptyList()
    val open = block.lBrace ?: return emptyList()
    val close = block.rBrace ?: return emptyList()
    val hasComments = generateSequence(open.nextSibling) { it.nextSibling }
      .takeWhile { it != close }
      .any { it is PsiComment }
    if (hasComments || !statement.canStandAlone(entry)) {
      return emptyList()
    }
    return listOf(
      TextEdit(
        start = open.textRange.startOffset,
        end = statement.textRange.startOffset,
        replacement = ""
      ),
      TextEdit(
        start = statement.textRange.endOffset,
        end = close.textRange.endOffset,
        replacement = ""
      )
    )
  }

  private fun KtExpression.canStandAlone(
    entry: KtWhenEntry
  ): Boolean = when (val base = unwrapped()) {
    is KtLambdaExpression,
    is KtDeclaration -> false
    is KtBinaryExpression -> base.operationToken !in KtTokens.ALL_ASSIGNMENTS ||
        (entry.parent as KtWhenExpression).isStatement()
    is KtLoopExpression -> (entry.parent as KtWhenExpression).isStatement()
    else -> true
  }

  private fun KtExpression.unwrapped(): KtExpression = when (this) {
    is KtLabeledExpression -> baseExpression
      ?.unwrapped()
      ?: this
    is KtAnnotatedExpression -> baseExpression
      ?.unwrapped()
      ?: this
    else -> this
  }

  private fun KtWhenExpression.isStatement(): Boolean {
    val block = parent as? KtBlockExpression ?: return false
    val owner = block.parent
    return block.statements.lastOrNull() != this ||
        owner is KtDeclarationWithBody ||
        owner is KtClassInitializer ||
        (owner is KtContainerNodeForControlStructureBody && owner.parent is KtLoopExpression)
  }
}
