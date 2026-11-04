package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtObjectDeclaration

/** Removes `{}` bodies of classes, interfaces, objects and enum entries. Object expressions keep theirs. */
internal object EmptyClassBodyRule : Rule {
  override val id = "emptyClassBody"

  override fun edits(file: KtFile): List<TextEdit> = PsiTreeUtil
    .collectElementsOfType(file, KtClassBody::class.java)
    .mapNotNull(::edit)

  private fun edit(body: KtClassBody): TextEdit? {
    if ((body.parent as? KtObjectDeclaration)?.isObjectLiteral() == true) return null
    val isEmpty = generateSequence(body.firstChild) { it.nextSibling }.all {
      it is PsiWhiteSpace || it.node.elementType == KtTokens.LBRACE || it.node.elementType == KtTokens.RBRACE
    }
    if (!isEmpty) return null
    val start = (body.prevSibling as? PsiWhiteSpace) ?: body
    return TextEdit(
      start = start.textRange.startOffset,
      end = body.textRange.endOffset,
      replacement = ""
    )
  }
}
