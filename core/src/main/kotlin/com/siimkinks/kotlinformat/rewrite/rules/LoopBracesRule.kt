package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.TreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLoopExpression

internal object LoopBracesRule : Rule {
  override val id = "loopBraces"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtLoopExpression>()
    .filter { it.needsBraces() && !it.isInsideLoopNeedingBraces() }
    .flatMap(::edits)

  private fun KtLoopExpression.needsBraces(): Boolean {
    val body = body ?: return false
    val container = node
      .findChildByType(KtNodeTypes.BODY)
      ?: return false
    return body !is KtBlockExpression &&
        (node.getChildren(null) + container.getChildren(null)).none { it.psi is PsiComment }
  }

  private fun KtLoopExpression.isInsideLoopNeedingBraces(): Boolean = generateSequence(
    parent,
    PsiElement::getParent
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

  private fun PsiElement.trailingLineComment(): PsiElement? {
    val next = TreeUtil
      .nextLeaf(node)
      ?: return null
    val candidate = when (next.psi) {
      is PsiWhiteSpace if '\n' in next.text -> return null
      is PsiWhiteSpace -> TreeUtil.nextLeaf(next)
      else -> next
    }
    return candidate
      ?.takeIf { it.elementType == KtTokens.EOL_COMMENT }
      ?.psi
  }
}
