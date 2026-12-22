package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtDeclarationWithBody
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtFunctionLiteral
import com.siimkinks.kotlinformat.syntax.KtReturnExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import org.jetbrains.kotlin.lexer.KtTokens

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
      previous is Comment ||
      next is Comment ||
      returned
        .comments()
        .isNotEmpty()
    ) {
      return null
    }
    val terminator = following
      .firstOrNull { it !is WhiteSpace }
      ?.takeIf { it.elementType == KtTokens.SEMICOLON }
    return TextEdit(
      start = returned.textRange.startOffset,
      end = (terminator ?: returned).textRange.endOffset,
      replacement = ""
    )
  }

  private fun SyntaxNode.isSeparator() = this is WhiteSpace || elementType == KtTokens.SEMICOLON
}
