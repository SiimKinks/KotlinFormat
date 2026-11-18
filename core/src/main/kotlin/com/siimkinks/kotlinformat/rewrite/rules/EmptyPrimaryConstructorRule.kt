package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtPrimaryConstructor
import org.jetbrains.kotlin.psi.KtScriptInitializer
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.psiUtil.isExpectDeclaration
import org.jetbrains.kotlin.psi.psiUtil.siblings

internal object EmptyPrimaryConstructorRule : Rule {
  override val id = "emptyPrimaryConstructor"

  private val classModifiers = listOf(
    KtTokens.DATA_KEYWORD,
    KtTokens.VALUE_KEYWORD,
    KtTokens.INLINE_KEYWORD
  )

  private val headerStarts = KtTokens
        .MODIFIER_KEYWORDS
        .types
        .filterIsInstance<KtKeywordToken>()
        .map(KtKeywordToken::getValue)
        .toSet() +
      "constructor" +
      "("

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtClass>()
    .mapNotNull(::edit)

  private fun edit(klass: KtClass): TextEdit? {
    val constructor = klass.primaryConstructor ?: return null
    val parameters = constructor.valueParameterList ?: return null
    val skip = parameters.parameters.isNotEmpty() ||
        constructor.modifierList != null ||
        constructor
          .node
          .comments()
          .isNotEmpty() ||
        klass.isInterface() ||
        klass.secondaryConstructors.isNotEmpty() ||
        classModifiers.any(klass::hasModifier) ||
        klass.isExpectDeclaration() ||
        klass.absorbsFollower(constructor)
    if (skip) return null
    return TextEdit(
      start = constructor
        .removalStart()
        ?: return null,
      end = constructor.textRange.endOffset,
      replacement = ""
    )
  }

  private fun KtClass.absorbsFollower(
    constructor: KtPrimaryConstructor
  ): Boolean {
    val endsHeader = constructor
      .siblings(withItself = false)
      .all(PsiElement::isTrivia)
    val next = siblings(withItself = false)
      .firstOrNull { !it.isTrivia() }
    val leaf = generateSequence(
      PsiTreeUtil.nextLeaf(this),
      PsiTreeUtil::nextLeaf
    )
    .firstOrNull { !it.isTrivia() }
    return endsHeader &&
        when (next) {
          is KtSecondaryConstructor -> true
          is KtDeclaration if next !is KtScriptInitializer -> false
          else -> leaf != null &&
              (leaf.text in headerStarts || leaf.text.startsWith("@"))
        }
  }
}

private fun PsiElement.isTrivia() = this is PsiWhiteSpace ||
    PsiTreeUtil.getParentOfType(this, PsiComment::class.java, false) != null
