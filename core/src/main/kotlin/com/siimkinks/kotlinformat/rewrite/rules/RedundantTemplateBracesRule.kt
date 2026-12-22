package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.KtBlockStringTemplateEntry
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtNameReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtThisExpression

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
        .comments()
        .isNotEmpty()
    ) {
      return null
    }
    return TextEdit(
      start = entry.textRange.startOffset,
      end = entry.textRange.endOffset,
      replacement = entry
        .firstChild
        ?.text
        ?.dropLast(1)
        .orEmpty() + expression.text
    )
  }
}
