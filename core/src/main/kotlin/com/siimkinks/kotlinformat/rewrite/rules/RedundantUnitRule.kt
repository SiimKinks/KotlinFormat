package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.shadows
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.KtNamedFunction
import com.siimkinks.kotlinformat.syntax.KtReturnExpression
import com.siimkinks.kotlinformat.syntax.descendantsOfType

internal object RedundantUnitRule : Rule {
  override val id = "redundantUnit"

  override fun edits(file: KtFile): List<TextEdit> {
    val edits = file
      .elementsOfType<KtNamedFunction>()
      .mapNotNull(::edit)
    val shadowed = edits.isNotEmpty() &&
        file.shadows(
          name = "Unit",
          fqName = "kotlin.Unit"
        )
    return when {
      shadowed -> emptyList()
      else -> edits
    }
  }

  private fun edit(function: KtNamedFunction): TextEdit? {
    val type = function.typeReference ?: return null
    val parameters = function.valueParameterList ?: return null
    val body = function.bodyBlockExpression ?: return null
    if (type.text != "Unit") return null
    val hasComments = generateSequence(parameters.nextSibling) { it.nextSibling }
      .takeWhile { it != type.nextSibling }
      .any {
        it.comments()
          .isNotEmpty()
      }
    if (hasComments || function.returnsValue(body)) return null
    return TextEdit(
      start = parameters.textRange.endOffset,
      end = type.textRange.endOffset,
      replacement = ""
    )
  }

  private fun KtNamedFunction.returnsValue(
    body: KtBlockExpression
  ): Boolean {
    val labels = generateSequence(parent as? KtLabeledExpression) { it.parent as? KtLabeledExpression }
          .mapNotNull(KtLabeledExpression::labelName)
          .toSet() +
        listOfNotNull(name)
    return body
      .descendantsOfType<KtReturnExpression>()
      .any {
        it.returnedExpression != null &&
            (it.labelName == null || it.labelName in labels)
      }
  }
}
