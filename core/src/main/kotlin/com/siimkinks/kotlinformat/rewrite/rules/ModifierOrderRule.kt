package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtModifierList
import com.siimkinks.kotlinformat.syntax.children
import org.jetbrains.kotlin.lexer.KtTokens

internal object ModifierOrderRule : Rule {
  override val id = "modifierOrder"

  private val order = listOf(
    "public",
    "protected",
    "private",
    "internal",
    "expect",
    "actual",
    "final",
    "open",
    "abstract",
    "sealed",
    "const",
    "external",
    "override",
    "lateinit",
    "tailrec",
    "vararg",
    "suspend",
    "inner",
    "enum",
    "annotation",
    "fun",
    "companion",
    "inline",
    "value",
    "infix",
    "operator",
    "data",
    "error"
  )

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtModifierList>()
    .flatMap(::edits)

  private fun edits(list: KtModifierList): List<TextEdit> {
    if (
      list.comments()
        .isNotEmpty()
    ) {
      return emptyList()
    }
    val keywords = list
      .children()
      .filter { it.elementType in KtTokens.MODIFIER_KEYWORDS }
      .toList()
      .filter { it.elementType != KtTokens.FUN_KEYWORD }
    if (keywords.any { it.text !in order }) return emptyList()
    val sorted = keywords.sortedBy {
      order.indexOf(it.text)
    }
    return keywords
      .zip(sorted)
      .filter { (slot, keyword) -> slot.text != keyword.text }
      .map { (slot, keyword) ->
        TextEdit(
          start = slot.startOffset,
          end = slot.startOffset + slot.textLength,
          replacement = keyword.text
        )
      }
  }
}
