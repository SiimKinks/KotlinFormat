package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.shadows
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtReturnExpression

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
        it.node
          .comments()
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
          .mapNotNull(KtLabeledExpression::getLabelName)
          .toSet() +
        listOfNotNull(name)
    return PsiTreeUtil
      .collectElementsOfType(body, KtReturnExpression::class.java)
      .any {
        it.returnedExpression != null &&
            (it.getLabelName() == null || it.getLabelName() in labels)
      }
  }
}
