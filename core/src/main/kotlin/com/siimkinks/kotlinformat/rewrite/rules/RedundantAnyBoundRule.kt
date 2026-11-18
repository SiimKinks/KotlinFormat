package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.codeLeafAfter
import com.siimkinks.kotlinformat.rewrite.codeLeafBefore
import com.siimkinks.kotlinformat.rewrite.shadows
import org.jetbrains.kotlin.com.intellij.openapi.util.TextRange
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtScriptInitializer
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtSimpleNameExpression
import org.jetbrains.kotlin.psi.KtTypeConstraint
import org.jetbrains.kotlin.psi.KtTypeConstraintList
import org.jetbrains.kotlin.psi.KtTypeParameter
import org.jetbrains.kotlin.psi.KtTypeParameterListOwner
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.psiUtil.siblings

internal object RedundantAnyBoundRule : Rule {
  override val id = "redundantAnyBound"

  override fun edits(file: KtFile): List<TextEdit> {
    val anyShadowed by lazy {
      file.shadows(
        name = "Any",
        fqName = "kotlin.Any"
      )
    }
    val kotlinShadowed by lazy {
      file.shadows(
        name = "kotlin",
        fqName = "kotlin"
      )
    }
    return file
      .elementsOfType<KtTypeParameterListOwner>()
      .flatMap { owner ->
        edits(
          owner = owner,
          isNullableAny = {
            when (it.text.filterNot { c -> c.isWhitespace() || c == '(' || c == ')' }) {
              "Any?" -> !anyShadowed
              "kotlin.Any?" -> !kotlinShadowed
              else -> false
            }
          }
        )
      }
  }

  private fun edits(
    owner: KtTypeParameterListOwner,
    isNullableAny: (KtTypeReference) -> Boolean
  ): List<TextEdit> {
    val constraints = owner.typeConstraints
    val redundant = owner.typeParameters.filter { parameter ->
      val bounds = listOfNotNull(parameter.extendsBound) +
          constraints
            .filter { it.subjectTypeParameterName?.getReferencedName() == parameter.name }
            .map { it.boundTypeReference }
      bounds
        .singleOrNull()
        ?.let(isNullableAny) == true
    }
    val names = redundant
      .map(KtTypeParameter::getName)
      .toSet()
    val inline = redundant.mapNotNull(::inlineEdit)
    val list = owner.typeConstraintList ?: return inline
    val removed = constraints.filter {
      it.firstChild is KtSimpleNameExpression &&
          it.subjectTypeParameterName?.getReferencedName() in names
    }
    return inline +
        constraintEdits(
          list = list,
          removed = removed
        )
  }

  private fun inlineEdit(parameter: KtTypeParameter): TextEdit? {
    val name = parameter.nameIdentifier ?: return null
    val bound = parameter.extendsBound ?: return null
    return removal(
      scope = parameter,
      range = TextRange(name.textRange.endOffset, bound.textRange.endOffset)
    )
  }

  private fun constraintEdits(
    list: KtTypeConstraintList,
    removed: List<KtTypeConstraint>
  ): List<TextEdit> {
    if (removed.isEmpty()) return emptyList()
    val constraints = list.constraints
    val kept = constraints - removed.toSet()
    val edits = when {
      kept.isEmpty() -> listOf(clauseRemoval(list))
      else -> {
        val lastKept = kept.last()
        val leading = removed
          .filter { it.textRange.startOffset < lastKept.textRange.startOffset }
          .map {
            val next = constraints[constraints.indexOf(it) + 1]
            removal(
              scope = list,
              range = TextRange(it.textRange.startOffset, next.textRange.startOffset)
            )
          }
        val trailing = when (removed.last()) {
          constraints.last() -> listOf(
            removal(
              scope = list,
              range = TextRange(lastKept.textRange.endOffset, list.textRange.endOffset)
            )
          )
          else -> emptyList()
        }
        leading + trailing
      }
    }
    return when {
      null in edits -> emptyList()
      else -> edits.filterNotNull()
    }
  }

  private fun clauseRemoval(
    list: KtTypeConstraintList
  ): TextEdit? {
    val owner = list.parent
    val keyword = owner
      .node
      .findChildByType(KtTokens.WHERE_KEYWORD)
      ?: return null
    val previous = keyword
      .psi
      .codeLeafBefore()
      ?: return null
    val next = list
      .codeLeafAfter()
      ?.takeIf { it.textRange.endOffset <= owner.textRange.endOffset }
    if (next == null && owner is KtClass && owner.absorbsFollower()) {
      return null
    }
    return removal(
      scope = owner,
      range = TextRange(
        previous.textRange.endOffset,
        next?.textRange
          ?.startOffset
          ?: list.textRange.endOffset
      ),
      replacement = next
        ?.let { " " }
        .orEmpty()
    )
  }

  private fun KtClass.absorbsFollower(): Boolean {
    val next = siblings(withItself = false)
      .firstOrNull { it !is PsiWhiteSpace && it !is PsiComment }
    return when (next) {
      null -> codeLeafAfter() != null
      is KtSecondaryConstructor,
      is KtScriptInitializer -> true
      is KtDeclaration -> false
      else -> next.node.elementType != KtTokens.RBRACE
    }
  }

  private fun removal(
    scope: PsiElement,
    range: TextRange,
    replacement: String = ""
  ): TextEdit? {
    val hasComments = scope
      .parent
      .node
      .comments()
      .any {
        range.intersectsStrict(it.textRange)
      }
    if (hasComments) return null
    return TextEdit(
      start = range.startOffset,
      end = range.endOffset,
      replacement = replacement
    )
  }
}
