package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtClassInitializer
import com.siimkinks.kotlinformat.syntax.KtContainerNodeForControlStructureBody
import com.siimkinks.kotlinformat.syntax.KtDeclaration
import com.siimkinks.kotlinformat.syntax.KtDeclarationWithBody
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.KtLambdaExpression
import com.siimkinks.kotlinformat.syntax.KtLoopExpression
import com.siimkinks.kotlinformat.syntax.KtWhenEntry
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import org.jetbrains.kotlin.lexer.KtTokens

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
      .any { it is Comment }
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
