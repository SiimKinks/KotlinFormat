package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtPrimaryConstructor

internal object RedundantConstructorKeywordRule : Rule {
  override val id = "redundantConstructorKeyword"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtPrimaryConstructor>()
    .mapNotNull(::edit)

  private fun edit(constructor: KtPrimaryConstructor): TextEdit? {
    constructor
      .getConstructorKeyword()
      ?: return null
    val parameters = constructor.valueParameterList ?: return null
    if (constructor.modifierList != null) return null
    val hasComments = generateSequence(constructor.firstChild) { it.nextSibling }
      .takeWhile { it != parameters }
      .any {
        it.node
          .comments()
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
  val previous = PsiTreeUtil.prevLeaf(this)
  val code = generateSequence(previous, PsiTreeUtil::prevLeaf)
    .firstOrNull { it !is PsiWhiteSpace }
  return when {
    PsiTreeUtil.getParentOfType(code, PsiComment::class.java, false) != null -> null
    previous is PsiWhiteSpace -> previous.textRange.startOffset
    else -> textRange.startOffset
  }
}
