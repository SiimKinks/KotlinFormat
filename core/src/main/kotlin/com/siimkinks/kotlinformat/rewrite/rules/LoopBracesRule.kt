package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtLoopExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import com.siimkinks.kotlinformat.syntax.children
import com.siimkinks.kotlinformat.syntax.nextLeaf
import com.siimkinks.kotlinformat.syntax.unwrapped
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.lexer.KtTokens

internal object LoopBracesRule : Rule {
  override val id = "loopBraces"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtLoopExpression>()
    .filter { it.needsBraces() && !it.isInsideLoopNeedingBraces() }
    .flatMap(::edits)

  private fun KtLoopExpression.needsBraces(): Boolean {
    val body = body ?: return false
    val container = this
      .findChildByType(KtNodeTypes.BODY)
      ?: return false
    return body.unwrapped() !is KtBlockExpression &&
        (children() + container.children()).none { it is Comment }
  }

  private fun KtLoopExpression.isInsideLoopNeedingBraces(): Boolean = generateSequence(
    parent,
    SyntaxNode::parent
  )
  .filterIsInstance<KtLoopExpression>()
  .any { it.needsBraces() }

  private fun edits(loop: KtLoopExpression): List<TextEdit> {
    val body = loop.body ?: return emptyList()
    val end = body.textRange.endOffset
    val comment = body.trailingLineComment()
    val close = when {
      comment == null -> TextEdit(
        start = end,
        end = end,
        replacement = " }"
      )
      else -> TextEdit(
        start = comment.textRange.endOffset,
        end = comment.textRange.endOffset,
        replacement = "\n}"
      )
    }
    return listOf(
      TextEdit(
        start = body.textRange.startOffset,
        end = body.textRange.startOffset,
        replacement = "{ "
      ),
      close
    )
  }

  private fun SyntaxNode.trailingLineComment(): SyntaxNode? {
    val next = nextLeaf() ?: return null
    val candidate = when (next) {
      is WhiteSpace if '\n' in next.text -> return null
      is WhiteSpace -> next.nextLeaf()
      else -> next
    }
    return candidate?.takeIf { it.elementType == KtTokens.EOL_COMMENT }
  }
}
