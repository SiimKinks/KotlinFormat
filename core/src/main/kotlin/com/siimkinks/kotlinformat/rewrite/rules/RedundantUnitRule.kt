package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtTypeAlias
import org.jetbrains.kotlin.psi.KtTypeParameter

internal object RedundantUnitRule : Rule {
  override val id = "redundantUnit"

  override fun edits(file: KtFile): List<TextEdit> = when {
    file.shadowsUnit() -> emptyList()
    else -> PsiTreeUtil
      .collectElementsOfType(file, KtNamedFunction::class.java)
      .mapNotNull(::edit)
  }

  private fun edit(function: KtNamedFunction): TextEdit? {
    val type = function.typeReference ?: return null
    val parameters = function.valueParameterList ?: return null
    val body = function.bodyBlockExpression ?: return null
    if (type.text != "Unit") return null
    val hasComments = generateSequence(parameters.nextSibling) { it.nextSibling }
      .takeWhile { it != type.nextSibling }
      .any { it.node.comments().isNotEmpty() }
    if (hasComments || function.returnsValue(body)) return null
    return TextEdit(
      start = parameters.textRange.endOffset,
      end = type.textRange.endOffset,
      replacement = ""
    )
  }

  private fun KtNamedFunction.returnsValue(body: KtBlockExpression): Boolean {
    val labels = generateSequence(parent as? KtLabeledExpression) { it.parent as? KtLabeledExpression }
      .mapNotNull(KtLabeledExpression::getLabelName)
      .toSet() + listOfNotNull(name)
    return PsiTreeUtil
      .collectElementsOfType(body, KtReturnExpression::class.java)
      .any { it.returnedExpression != null && (it.getLabelName() == null || it.getLabelName() in labels) }
  }

  private fun KtFile.shadowsUnit(): Boolean {
    val declaresUnit = PsiTreeUtil
      .collectElementsOfType(this, KtNamedDeclaration::class.java)
      .any { it.name == "Unit" && (it is KtClassOrObject || it is KtTypeAlias || it is KtTypeParameter) }
    val importsUnit = importDirectives.any {
      it.importedName?.asString() == "Unit" && it.importedFqName?.asString() != "kotlin.Unit"
    }
    return declaresUnit || importsUnit
  }
}
