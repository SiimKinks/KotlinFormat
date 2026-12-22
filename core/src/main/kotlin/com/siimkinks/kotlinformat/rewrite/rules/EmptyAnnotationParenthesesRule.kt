package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.codeLeafAfter
import com.siimkinks.kotlinformat.syntax.KtAnnotationEntry
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtFunctionType
import com.siimkinks.kotlinformat.syntax.KtParameterList
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.firstChild
import org.jetbrains.kotlin.lexer.KtTokens

internal object EmptyAnnotationParenthesesRule : Rule {
  override val id = "emptyAnnotationParentheses"

  private val continuingTokens = setOf(
    KtTokens.LT,
    KtTokens.DOT,
    KtTokens.SAFE_ACCESS,
    KtTokens.ERROR_SAFE_ACCESS,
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
    if (arguments.arguments.isNotEmpty()) {
      return null
    }
    val start = callee.textRange.endOffset
    val end = arguments.textRange.endOffset
    val hasComments = entry
      .comments()
      .any { it.startOffset in start until end }
    if (hasComments) return null
    val next = entry.codeLeafAfter()
    val nextType = next?.elementType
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

  private fun SyntaxNode.startsFunctionType(): Boolean {
    val parameters = parent as? KtParameterList ?: return false
    return parameters.parent is KtFunctionType &&
        parameters.firstChild == this
  }
}
