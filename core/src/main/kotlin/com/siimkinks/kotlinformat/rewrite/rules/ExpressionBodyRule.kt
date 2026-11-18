package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtReturnExpression

/**
 * Turns `fun f(): T { return x }` into `fun f(): T = x`, and `get() { return x }` into `get() = x`. Only declarations
 * with an explicit type are changed, so the declared type stays the same.
 */
internal object ExpressionBodyRule : Rule {
  override val id = "expressionBody"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtDeclarationWithBody>()
    .filter(::hasExplicitType)
    .mapNotNull(::edit)

  private fun hasExplicitType(
    declaration: KtDeclarationWithBody
  ) = when (declaration) {
    is KtNamedFunction -> declaration.typeReference != null
    is KtPropertyAccessor -> declaration.isGetter &&
        (declaration.typeReference != null || (declaration.parent as? KtProperty)?.typeReference != null)
    else -> false
  }

  private fun edit(declaration: KtDeclarationWithBody): TextEdit? {
    val block = declaration.bodyBlockExpression ?: return null
    val returned = block
      .statements
      .singleOrNull() as? KtReturnExpression
      ?: return null
    if (returned.getTargetLabel() != null) return null
    val expression = returned.returnedExpression ?: return null
    val expressionRange = expression.textRange
    val hasComments = block
      .node
      .comments()
      .any {
        !expressionRange.contains(it.textRange)
      }
    if (hasComments) return null
    return TextEdit(
      start = block.textRange.startOffset,
      end = block.textRange.endOffset,
      replacement = "= ${expression.text}"
    )
  }
}
