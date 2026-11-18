package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtModifierListOwner
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtPrimaryConstructor
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtScript
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtTypeAlias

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
      .map { it.parent.parent as KtPropertyAccessor }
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

  private fun removableKeyword(list: KtModifierList): PsiElement? {
    val keywords = list.node.getChildren(KtTokens.MODIFIER_KEYWORDS)
    val public = keywords
      .singleOrNull { it.elementType == KtTokens.PUBLIC_KEYWORD }
      ?: return null
    val owner = list.parent as? KtModifierListOwner ?: return null
    val conflicting = keywords.any {
      it.elementType in otherVisibilities ||
          it.elementType == KtTokens.OVERRIDE_KEYWORD
    }
    return public.psi.takeIf { !conflicting && owner.defaultsToPublic() }
  }

  private fun KtModifierListOwner.defaultsToPublic(): Boolean = when (this) {
    is KtEnumEntry -> false
    is KtClassOrObject,
    is KtNamedFunction,
    is KtProperty,
    is KtTypeAlias -> isMemberOrTopLevel()
    is KtPrimaryConstructor -> getContainingClassOrObject()
      .allowsPublicConstructors()
    is KtSecondaryConstructor -> parent is KtClassBody &&
        getContainingClassOrObject()
          .allowsPublicConstructors()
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

  private fun KtClassOrObject.allowsPublicConstructors() =
      this is KtClass &&
      !isEnum() &&
      !hasModifier(KtTokens.SEALED_KEYWORD)

  private fun KtProperty.isPublic() =
      otherVisibilities.none(::hasModifier) &&
      (!hasModifier(KtTokens.OVERRIDE_KEYWORD) || hasModifier(KtTokens.PUBLIC_KEYWORD))

  private fun PsiElement.emptiesAccessor(): Boolean {
    val accessor = parent.parent as? KtPropertyAccessor ?: return false
    val onlyKeyword = accessor
      .modifierList
      ?.node
      ?.getChildren(null)
      ?.singleOrNull { it.psi !is PsiWhiteSpace }
      ?.psi == this
    return onlyKeyword &&
        accessor.isBodyless() &&
        nextLeaf()?.isComment() != true
  }

  private fun edits(keyword: PsiElement): List<TextEdit> {
    val next = keyword
      .nextLeaf()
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
    val whitespace = PsiTreeUtil.prevLeaf(keyword) as? PsiWhiteSpace
    val previous = keyword.previousLeaf()
    val endsLine = next.node.elementType == KtTokens.EOL_COMMENT ||
        (PsiTreeUtil.nextLeaf(next) as? PsiWhiteSpace)?.textContains('\n') == true
    val owner = keyword.parent.parent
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
    val blankLines = generateSequence(next, PsiTreeUtil::nextLeaf)
      .takeWhile { it is PsiWhiteSpace || it.isComment() }
      .filter {
        it is PsiWhiteSpace &&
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

private fun PsiElement.nextLeaf(): PsiElement? = generateSequence(
  PsiTreeUtil.nextLeaf(this),
  PsiTreeUtil::nextLeaf
)
.firstOrNull { it !is PsiWhiteSpace && it.textLength > 0 }

private fun PsiElement.previousLeaf(): PsiElement? = generateSequence(
  PsiTreeUtil.prevLeaf(this),
  PsiTreeUtil::prevLeaf
)
.firstOrNull { it !is PsiWhiteSpace && it.textLength > 0 }

private fun PsiElement.isComment() = PsiTreeUtil.getParentOfType(this, PsiComment::class.java, false) != null
