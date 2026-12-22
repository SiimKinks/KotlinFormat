package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtClass
import com.siimkinks.kotlinformat.syntax.KtDeclaration
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtPrimaryConstructor
import com.siimkinks.kotlinformat.syntax.KtScriptInitializer
import com.siimkinks.kotlinformat.syntax.KtSecondaryConstructor
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import com.siimkinks.kotlinformat.syntax.nextLeaf
import com.siimkinks.kotlinformat.syntax.nextSiblings
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens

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
          .comments()
          .isNotEmpty() ||
        klass.isInterface ||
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
      .nextSiblings()
      .all(SyntaxNode::isTrivia)
    val next = nextSiblings()
      .firstOrNull { !it.isTrivia() }
    val leaf = generateSequence(nextLeaf(), SyntaxNode::nextLeaf)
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

private fun SyntaxNode.isTrivia() = this is WhiteSpace || this is Comment
