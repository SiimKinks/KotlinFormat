package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

internal object EmptyCallParenthesesRule : Rule {
  override val id = "emptyCallParentheses"

  private val keywords = (KtTokens.SOFT_KEYWORDS.types + KtTokens.MODIFIER_KEYWORDS.types)
    .filterIsInstance<KtKeywordToken>()
    .map(KtKeywordToken::getValue)
    .toSet()

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtCallExpression>()
    .mapNotNull(::edit)

  private fun edit(call: KtCallExpression): TextEdit? {
    val arguments = call.valueArgumentList ?: return null
    val lambda = call
      .lambdaArguments
      .firstOrNull()
      ?: return null
    val callee = call.calleeExpression as? KtNameReferenceExpression ?: return null
    if (arguments.arguments.isNotEmpty() || callee.text in keywords) {
      return null
    }
    if (lambda.getArgumentExpression() !is KtLambdaExpression) {
      return null
    }
    val hasComments = generateSequence<PsiElement>(arguments) { it.nextSibling }
      .takeWhile { it != lambda }
      .any {
        it.node
          .comments()
          .isNotEmpty()
      }
    if (hasComments) return null
    return TextEdit(
      start = arguments.textRange.startOffset,
      end = lambda.textRange.startOffset,
      replacement = " "
    )
  }
}
