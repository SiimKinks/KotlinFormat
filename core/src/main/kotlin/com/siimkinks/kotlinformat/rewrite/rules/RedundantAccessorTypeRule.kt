package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.openapi.util.TextRange
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionType
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtTypeReference

/**
 * Removes the parameter type of a setter, which always equals the property's type, and the return type of a getter when
 * the property declares the same type.
 */
internal object RedundantAccessorTypeRule : Rule {
  override val id = "redundantAccessorType"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtPropertyAccessor>()
    .filter { skipReason(it) == null }
    .mapNotNull(::removedRange)
    .map {
      TextEdit(
        start = it.startOffset,
        end = it.endOffset,
        replacement = ""
      )
    }

  private fun skipReason(accessor: KtPropertyAccessor): String? {
    val range = removedRange(accessor) ?: return "no type"
    return when {
      accessor
        .node
        .comments()
        .any {
          range.intersects(it.textRange)
        } -> "comment"
      accessor.isSetter && accessor.parameter?.defaultValue != null -> "default value"
      accessor.isSetter && !accessor.hasRedundantParameterType() -> "setter type may differ in annotations"
      accessor.isGetter && accessor.property.typeReference == null -> "getter type defines the property type"
      accessor.isGetter &&
          !accessor.typeReference.sameTypeAs(accessor.property.typeReference) -> "getter type written differently"
      accessor.isGetter && !accessor.hasBody() -> "getter without body"
      else -> null
    }
  }

  private fun removedRange(
    accessor: KtPropertyAccessor
  ): TextRange? {
    val (before, type) = when {
      accessor.isSetter -> accessor.parameter?.let { it.nameIdentifier to it.typeReference }
      else -> accessor.parameterList?.rightParenthesis to accessor.typeReference
    }
    ?: return null
    if (before == null || type == null) return null
    return TextRange(before.textRange.endOffset, type.textRange.endOffset)
  }
}

internal fun KtPropertyAccessor.hasRedundantParameterType(): Boolean {
  val type = parameter?.typeReference ?: return true
  val propertyType = property.typeReference ?: property.getter?.typeReference
  return type.sameTypeAs(propertyType) ||
      (!type.mayCarryAnnotations() && propertyType?.mayCarryAnnotations() != true)
}

internal fun KtTypeReference?.sameTypeAs(
  other: KtTypeReference?
): Boolean = this != null &&
    other != null &&
    text.collapseWhitespace() == other.text.collapseWhitespace()

private fun KtTypeReference.mayCarryAnnotations() = PsiTreeUtil.findChildOfAnyType(
  this,
  false,
  KtAnnotationEntry::class.java,
  KtFunctionType::class.java
) != null
