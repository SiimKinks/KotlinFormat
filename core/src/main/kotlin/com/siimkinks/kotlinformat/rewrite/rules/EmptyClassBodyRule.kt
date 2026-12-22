package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.KtClassBody
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtObjectDeclaration
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import org.jetbrains.kotlin.lexer.KtTokens

/** Removes `{}` bodies of classes, interfaces, objects and enum entries. Object expressions keep theirs. */
internal object EmptyClassBodyRule : Rule {
  override val id = "emptyClassBody"

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtClassBody>()
    .mapNotNull(::edit)

  private fun edit(body: KtClassBody): TextEdit? {
    if ((body.parent as? KtObjectDeclaration)?.isObjectLiteral == true) {
      return null
    }
    val isEmpty = generateSequence(body.firstChild) { it.nextSibling }.all {
      it is WhiteSpace ||
          it.elementType == KtTokens.LBRACE ||
          it.elementType == KtTokens.RBRACE
    }
    if (!isEmpty) return null
    val start = (body.prevSibling as? WhiteSpace) ?: body
    return TextEdit(
      start = start.textRange.startOffset,
      end = body.textRange.endOffset,
      replacement = ""
    )
  }
}
