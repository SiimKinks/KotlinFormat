package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtFile

/** Wraps `&&` operands of `||` in parentheses, so `a && b || c` reads as `(a && b) || c`. */
internal object ClarifyingParenthesesRule : Rule {
  override val id = "clarifyingParentheses"

  override fun edits(file: KtFile): List<TextEdit> = PsiTreeUtil
    .collectElementsOfType(file, KtBinaryExpression::class.java)
    .filter { it.operationToken == KtTokens.OROR }
    .flatMap { listOfNotNull(it.left, it.right) }
    .filter { (it as? KtBinaryExpression)?.operationToken == KtTokens.ANDAND }
    .flatMap { operand ->
      listOf(
        TextEdit(
          start = operand.textRange.startOffset,
          end = operand.textRange.startOffset,
          replacement = "("
        ),
        TextEdit(
          start = operand.textRange.endOffset,
          end = operand.textRange.endOffset,
          replacement = ")"
        )
      )
    }
}
