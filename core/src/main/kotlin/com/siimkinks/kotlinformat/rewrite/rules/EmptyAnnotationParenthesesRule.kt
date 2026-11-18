package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.codeLeafAfter
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionType
import org.jetbrains.kotlin.psi.KtParameterList

internal object EmptyAnnotationParenthesesRule : Rule {
  override val id = "emptyAnnotationParentheses"

  private val continuingTokens = setOf(
    KtTokens.LT,
    KtTokens.DOT,
    KtTokens.SAFE_ACCESS,
    KtTokens.EXCL
  )

  override fun edits(file: KtFile): List<TextEdit> {
    val text = file.text
    return file
      .elementsOfType<KtAnnotationEntry>()
      .mapNotNull {
        edit(
          entry = it,
          text = text
        )
      }
  }

  private fun edit(
    entry: KtAnnotationEntry,
    text: String
  ): TextEdit? {
    val arguments = entry.valueArgumentList ?: return null
    val callee = entry.calleeExpression ?: return null
    if (
      arguments.arguments.isNotEmpty() ||
      entry.lambdaArguments.isNotEmpty()
    ) {
      return null
    }
    val start = callee.textRange.endOffset
    val end = arguments.textRange.endOffset
    val hasComments = entry
      .node
      .comments()
      .any { it.startOffset in start until end }
    if (hasComments) return null
    val next = entry.codeLeafAfter()
    val nextType = next
      ?.node
      ?.elementType
    if (
      nextType in continuingTokens ||
      (nextType == KtTokens.LPAR && !next.startsFunctionType())
    ) {
      return null
    }
    return TextEdit(
      start = start,
      end = end,
      replacement = when {
        text.getOrNull(end)
          ?.let { it.isWhitespace() || it == ']' } != false -> ""
        else -> " "
      }
    )
  }

  private fun PsiElement.startsFunctionType(): Boolean {
    val parameters = parent as? KtParameterList ?: return false
    return parameters.parent is KtFunctionType &&
        parameters.firstChild == this
  }
}
