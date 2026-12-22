package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtClass
import com.siimkinks.kotlinformat.syntax.KtClassBody
import com.siimkinks.kotlinformat.syntax.KtClassOrObject
import com.siimkinks.kotlinformat.syntax.KtEnumEntry
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtModifierList
import com.siimkinks.kotlinformat.syntax.KtModifierListOwner
import com.siimkinks.kotlinformat.syntax.KtNamedFunction
import com.siimkinks.kotlinformat.syntax.KtParameter
import com.siimkinks.kotlinformat.syntax.KtPrimaryConstructor
import com.siimkinks.kotlinformat.syntax.KtProperty
import com.siimkinks.kotlinformat.syntax.KtPropertyAccessor
import com.siimkinks.kotlinformat.syntax.KtScript
import com.siimkinks.kotlinformat.syntax.KtSecondaryConstructor
import com.siimkinks.kotlinformat.syntax.KtTypeAlias
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import com.siimkinks.kotlinformat.syntax.children
import com.siimkinks.kotlinformat.syntax.nextLeaf
import com.siimkinks.kotlinformat.syntax.prevLeaf
import org.jetbrains.kotlin.lexer.KtTokens

internal object RedundantPublicRule : Rule {
  override val id = "redundantPublic"

  private val otherVisibilities = listOf(
    KtTokens.PRIVATE_KEYWORD,
    KtTokens.PROTECTED_KEYWORD,
    KtTokens.INTERNAL_KEYWORD
  )

  override fun edits(file: KtFile): List<TextEdit> {
    val (emptied, keywords) = file
      .elementsOfType<KtModifierList>()
      .mapNotNull(::removableKeyword)
      .partition { it.emptiesAccessor() }
    val accessorEdits = emptied
      .map { it.parent?.parent as KtPropertyAccessor }
      .groupBy(KtPropertyAccessor::property)
      .flatMap { (property, bodyless) ->
        RedundantAccessorRule.removalEdits(
          property = property,
          redundant = bodyless,
          keepsModifiers = { false }
        )
      }
    return keywords.flatMap(::edits) + accessorEdits
  }

  private fun removableKeyword(list: KtModifierList): SyntaxNode? {
    val keywords = list
      .children()
      .filter { it.elementType in KtTokens.MODIFIER_KEYWORDS }
      .toList()
    val public = keywords
      .singleOrNull { it.elementType == KtTokens.PUBLIC_KEYWORD }
      ?: return null
    val owner = list.parent as? KtModifierListOwner ?: return null
    val conflicting = keywords.any {
      it.elementType in otherVisibilities ||
          it.elementType == KtTokens.OVERRIDE_KEYWORD
    }
    return public.takeIf { !conflicting && owner.defaultsToPublic() }
  }

  private fun KtModifierListOwner.defaultsToPublic(): Boolean = when (this) {
    is KtEnumEntry -> false
    is KtClassOrObject,
    is KtNamedFunction,
    is KtProperty,
    is KtTypeAlias -> isMemberOrTopLevel()
    is KtPrimaryConstructor -> containingClassOrObject.allowsPublicConstructors()
    is KtSecondaryConstructor -> parent is KtClassBody &&
        containingClassOrObject.allowsPublicConstructors()
    is KtParameter -> hasValOrVar() && parent?.parent is KtPrimaryConstructor
    is KtPropertyAccessor -> property.isMemberOrTopLevel() && property.isPublic()
    else -> false
  }

  private fun KtModifierListOwner.isMemberOrTopLevel(): Boolean = when (val container = parent) {
    is KtFile,
    is KtClassBody -> true
    is KtBlockExpression -> container.parent is KtScript
    else -> false
  }

  private fun KtClassOrObject?.allowsPublicConstructors() =
      this is KtClass &&
      !isEnum &&
      !hasModifier(KtTokens.SEALED_KEYWORD)

  private fun KtProperty.isPublic() =
      otherVisibilities.none(::hasModifier) &&
      (!hasModifier(KtTokens.OVERRIDE_KEYWORD) || hasModifier(KtTokens.PUBLIC_KEYWORD))

  private fun SyntaxNode.emptiesAccessor(): Boolean {
    val accessor = parent?.parent as? KtPropertyAccessor ?: return false
    val onlyKeyword = accessor
      .modifierList
      ?.children()
      ?.singleOrNull { it !is WhiteSpace } == this
    return onlyKeyword &&
        accessor.isBodyless() &&
        followingLeaf()
          ?.isComment() != true
  }

  private fun edits(keyword: SyntaxNode): List<TextEdit> {
    val next = keyword
      .followingLeaf()
      ?: return emptyList()
    if (!next.isComment()) {
      return listOf(
        TextEdit(
          start = keyword.textRange.startOffset,
          end = next.textRange.startOffset,
          replacement = ""
        )
      )
    }
    val whitespace = keyword.prevLeaf() as? WhiteSpace
    val previous = keyword.previousLeaf()
    val endsLine = next.elementType == KtTokens.EOL_COMMENT ||
        (next.nextLeaf() as? WhiteSpace)?.textContains('\n') == true
    val owner = keyword.parent?.parent
    val separator = when {
      previous == null -> ""
      previous.isComment() -> whitespace?.text.orEmpty()
      owner is KtPrimaryConstructor && endsLine -> return emptyList()
      owner is KtParameter && endsLine -> "\n"
      owner is KtPrimaryConstructor || owner is KtParameter -> " "
      whitespace
        ?.text
        .orEmpty()
        .count { it == '\n' } >= 2 -> "\n\n"
      else -> "\n"
    }
    val blankLines = generateSequence(next, SyntaxNode::nextLeaf)
      .takeWhile { it is WhiteSpace || it.isComment() }
      .filter {
        it is WhiteSpace &&
            !it.isComment() &&
            it.text.count { char -> char == '\n' } >= 2
      }
      .map {
        TextEdit(
          start = it.textRange.startOffset,
          end = it.textRange.endOffset,
          replacement = "\n"
        )
      }
    return blankLines.toList() +
        TextEdit(
          start = whitespace
            ?.textRange
            ?.startOffset
            ?: keyword.textRange.startOffset,
          end = next.textRange.startOffset,
          replacement = separator
        )
  }
}

private fun SyntaxNode.followingLeaf(): SyntaxNode? = generateSequence(
  nextLeaf(),
  SyntaxNode::nextLeaf
)
.firstOrNull { it !is WhiteSpace && it.textLength > 0 }

private fun SyntaxNode.previousLeaf(): SyntaxNode? = generateSequence(
  prevLeaf(),
  SyntaxNode::prevLeaf
)
.firstOrNull { it !is WhiteSpace && it.textLength > 0 }

private fun SyntaxNode.isComment() = this is Comment
