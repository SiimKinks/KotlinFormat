package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.psi.KtBlockStringTemplateEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtThisExpression

internal object RedundantTemplateBracesRule : Rule {
  override val id = "redundantTemplateBraces"

  override fun edits(file: KtFile): List<TextEdit> {
    val source = file.text
    return file
      .elementsOfType<KtBlockStringTemplateEntry>()
      .mapNotNull { entry ->
        edit(
          entry = entry,
          source = source
        )
      }
  }

  private fun edit(
    entry: KtBlockStringTemplateEntry,
    source: String
  ): TextEdit? {
    val expression = entry.expression ?: return null
    val isSimple =
        (expression is KtNameReferenceExpression && '`' !in expression.text) ||
        (expression is KtThisExpression && expression.text == "this")
    val next = source.getOrNull(entry.textRange.endOffset)
    val joinsNext = next != null && (next.isLetterOrDigit() || next == '_')
    if (
      !isSimple ||
      joinsNext ||
      entry
        .node
        .comments()
        .isNotEmpty()
    ) {
      return null
    }
    return TextEdit(
      start = entry.textRange.startOffset,
      end = entry.textRange.endOffset,
      replacement = entry
        .node
        .firstChildNode
        .text
        .dropLast(1) + expression.text
    )
  }
}
