package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtPrimaryConstructor
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import com.siimkinks.kotlinformat.syntax.prevLeaf

internal object RedundantConstructorKeywordRule : Rule {
  override val id = "redundantConstructorKeyword"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtPrimaryConstructor>()
    .mapNotNull(::edit)

  private fun edit(constructor: KtPrimaryConstructor): TextEdit? {
    constructor.constructorKeyword ?: return null
    val parameters = constructor.valueParameterList ?: return null
    if (constructor.modifierList != null) return null
    val hasComments = generateSequence(constructor.firstChild) { it.nextSibling }
      .takeWhile { it != parameters }
      .any {
        it.comments()
          .isNotEmpty()
      }
    if (hasComments) return null
    return TextEdit(
      start = constructor
        .removalStart()
        ?: return null,
      end = parameters.textRange.startOffset,
      replacement = ""
    )
  }
}

internal fun KtPrimaryConstructor.removalStart(): Int? {
  val previous = prevLeaf()
  val code = generateSequence(previous, SyntaxNode::prevLeaf)
    .firstOrNull { it !is WhiteSpace }
  return when {
    code is Comment -> null
    previous is WhiteSpace -> previous.textRange.startOffset
    else -> textRange.startOffset
  }
}
