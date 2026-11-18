package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtReturnExpression

internal object RedundantReturnRule : Rule {
  override val id = "redundantReturn"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtDeclarationWithBody>()
    .filterNot { it is KtFunctionLiteral }
    .mapNotNull(::edit)

  private fun edit(declaration: KtDeclarationWithBody): TextEdit? {
    val block = declaration.bodyBlockExpression ?: return null
    val returned = block
      .statements
      .lastOrNull() as? KtReturnExpression
      ?: return null
    if (
      returned.returnedExpression != null ||
      returned.labelQualifier != null
    ) {
      return null
    }
    val previous = generateSequence(returned.prevSibling) { it.prevSibling }
      .firstOrNull { !it.isSeparator() }
    val following = generateSequence(returned.nextSibling) { it.nextSibling }
    val next = following.firstOrNull { !it.isSeparator() }
    if (
      previous is PsiComment ||
      next is PsiComment ||
      returned
        .node
        .comments()
        .isNotEmpty()
    ) {
      return null
    }
    val terminator = following
      .firstOrNull { it !is PsiWhiteSpace }
      ?.takeIf { it.node.elementType == KtTokens.SEMICOLON }
    return TextEdit(
      start = returned.textRange.startOffset,
      end = (terminator ?: returned).textRange.endOffset,
      replacement = ""
    )
  }

  private fun PsiElement.isSeparator() = this is PsiWhiteSpace || node.elementType == KtTokens.SEMICOLON
}
