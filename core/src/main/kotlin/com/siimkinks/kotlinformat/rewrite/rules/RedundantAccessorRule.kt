package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.openapi.util.TextRange
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtScript

/**
 * Removes accessors that restate the default, `get() = field` and `set(value) { field = value }`. An accessor with
 * annotations or modifiers keeps them as `private set` or `@Inject set`.
 */
internal object RedundantAccessorRule : Rule {
  override val id = "redundantAccessor"

  private val propertyModifiers = listOf(
    KtTokens.LATEINIT_KEYWORD,
    KtTokens.ABSTRACT_KEYWORD,
    KtTokens.EXPECT_KEYWORD,
    KtTokens.EXTERNAL_KEYWORD,
    KtTokens.INLINE_KEYWORD
  )

  private val joiningTokens = listOf(
    KtTokens.LPAR,
    KtTokens.LBRACE,
    KtTokens.LBRACKET,
    KtTokens.PLUSPLUS,
    KtTokens.MINUSMINUS
  )

  override fun edits(file: KtFile): List<TextEdit> = file
    .elementsOfType<KtProperty>()
    .flatMap { property ->
      removalEdits(
        property = property,
        redundant = property.accessors.filter {
          it.restatesDefault() ||
              (it.isBodyless() && it.modifierList == null)
        },
        keepsModifiers = { it.modifierList != null }
      )
    }

  internal fun removalEdits(
    property: KtProperty,
    redundant: List<KtPropertyAccessor>,
    keepsModifiers: (KtPropertyAccessor) -> Boolean
  ): List<TextEdit> {
    val accessors = property.accessors
    val applied = redundant.filter {
      skipReason(
        accessor = it,
        whole = !keepsModifiers(it)
      ) == null
    }
    val removed = applied.filterNot(keepsModifiers)
    return applied.map { accessor ->
      val next = accessors.getOrNull(accessors.indexOf(accessor) + 1)
      when {
        accessor !in removed &&
            next != null &&
            next !in removed -> TextEdit(
              start = accessor.namePlaceholder.textRange.endOffset,
              end = next.textRange.startOffset,
              replacement = "\n"
            )
        accessor !in removed -> TextEdit(
          start = accessor.namePlaceholder.textRange.endOffset,
          end = (accessor.bodyExpression ?: accessor).textRange.endOffset,
          replacement = ""
        )
        next != null && next !in removed -> TextEdit(
          start = accessor.textRange.startOffset,
          end = next.textRange.startOffset,
          replacement = ""
        )
        else -> TextEdit(
          start = accessor
            .codeBefore()
            .textRange
            .endOffset,
          end = accessor
            .lastCode()
            .textRange
            .endOffset,
          replacement = ""
        )
      }
    }
  }

  private fun KtPropertyAccessor.restatesDefault(): Boolean = when {
    isGetter -> returnedExpression()
      .isField()
    else -> {
      val assignment = (bodyExpression as? KtBlockExpression)
        ?.statements
        ?.singleOrNull() as? KtBinaryExpression
      val assigned = assignment?.right as? KtNameReferenceExpression
      val name = parameter?.name
      assignment?.operationToken == KtTokens.EQ &&
          assignment.left.isField() &&
          name != null &&
          name != "field" &&
          assigned?.getReferencedName() == name
    }
  }

  private fun skipReason(
    accessor: KtPropertyAccessor,
    whole: Boolean
  ): String? {
    val body = bodyReason(accessor).takeUnless {
      accessor.isBodyless()
    }
    return hiddenErrorReason(accessor)
      ?: body
      ?: tokenReason(
        accessor = accessor,
        whole = whole
      )
  }

  private fun hiddenErrorReason(
    accessor: KtPropertyAccessor
  ): String? {
    val property = accessor.property
    return when {
      property.isLocal && property.parent?.parent !is KtScript -> "local property"
      property.fieldDeclaration != null -> "explicit backing field"
      property.hasModifier(KtTokens.CONST_KEYWORD) -> "const property"
      property.annotationEntries.any { it.shortName?.asString() == "JvmField" } -> "@JvmField property"
      accessor.isSetter && !property.isVar -> "setter of a val"
      else -> null
    }
  }

  private fun bodyReason(accessor: KtPropertyAccessor): String? {
    val property = accessor.property
    val owner = (property.parent as? KtClassBody)?.parent as? KtClass
    return when {
      property.hasDelegate() -> "delegated property"
      property.receiverTypeReference != null -> "extension property"
      propertyModifiers.any(property::hasModifier) -> "lateinit, abstract, expect, external or inline property"
      owner != null &&
          (
            owner.isInterface() ||
            owner.hasModifier(KtTokens.EXPECT_KEYWORD) ||
            owner.hasModifier(KtTokens.EXTERNAL_KEYWORD)
          ) -> "interface, expect or external class"
      accessor.hasModifier(KtTokens.INLINE_KEYWORD) ||
          accessor.hasModifier(KtTokens.EXTERNAL_KEYWORD) -> "inline or external accessor"
      accessor.contractDescription != null -> "contract"
      accessor.isGetter &&
          !property.isVar &&
          !property.isOpenMember(owner) -> "val getter"
      accessor.isGetter &&
          accessor.typeReference != null &&
          !accessor.typeReference.sameTypeAs(property.typeReference) -> "getter type"
      accessor.isSetter && accessor.parameter?.modifierList != null -> "setter parameter modifiers"
      accessor.isSetter && property.initializer == null -> "setter without initializer"
      accessor.isSetter && !accessor.hasRedundantParameterType() -> "setter type may differ in annotations"
      else -> null
    }
  }

  private fun tokenReason(
    accessor: KtPropertyAccessor,
    whole: Boolean
  ): String? {
    val property = accessor.property
    val next = property.accessors.getOrNull(property.accessors.indexOf(accessor) + 1)
    val before = when {
      whole -> accessor.codeBefore()
      else -> accessor.namePlaceholder
    }
    val checked = TextRange(
      before.textRange.endOffset,
      next?.textRange
        ?.startOffset
        ?: accessor.textRange.endOffset
    )
    return when {
      property
        .node
        .comments()
        .any {
          checked.intersects(it.textRange)
        } -> "comment"
      property.joinsNext() -> "next statement could join"
      else -> null
    }
  }

  private fun KtPropertyAccessor.returnedExpression(): KtExpression? = when (val body = bodyExpression) {
    is KtBlockExpression -> (body.statements.singleOrNull() as? KtReturnExpression)
      ?.takeIf { it.getTargetLabel() == null }
      ?.returnedExpression
    else -> body
  }

  private fun KtExpression?.isField() = this is KtNameReferenceExpression && text == "field"

  private fun KtProperty.isOpenMember(owner: KtClass?): Boolean {
    val open = hasModifier(KtTokens.OPEN_KEYWORD) ||
        (hasModifier(KtTokens.OVERRIDE_KEYWORD) && !hasModifier(KtTokens.FINAL_KEYWORD))
    val subclassable = owner != null &&
        !owner.isInterface() &&
        !owner.isEnum() &&
        listOf(
          KtTokens.OPEN_KEYWORD,
          KtTokens.ABSTRACT_KEYWORD,
          KtTokens.SEALED_KEYWORD
        )
        .any(owner::hasModifier)
    return open && subclassable
  }

  private fun PsiElement.codeBefore(): PsiElement = generateSequence(PsiTreeUtil.prevLeaf(this)) {
    PsiTreeUtil.prevLeaf(it)
  }
  .first { it.isCode() && it.node.elementType != KtTokens.SEMICOLON }

  private fun PsiElement.lastCode(): PsiElement = generateSequence(PsiTreeUtil.lastChild(this)) {
    PsiTreeUtil.prevLeaf(it)
  }
  .first { it.isCode() && it.node.elementType != KtTokens.SEMICOLON }

  private fun KtProperty.joinsNext(): Boolean {
    val following = generateSequence(PsiTreeUtil.nextLeaf(this)) {
      PsiTreeUtil.nextLeaf(it)
    }
    .filter(PsiElement::isCode)
    .dropWhile { it.node.elementType == KtTokens.SEMICOLON }
    val next = following
      .firstOrNull()
      ?: return false
    val afterModifiers = following.firstOrNull {
      PsiTreeUtil.getParentOfType(
        it,
        false,
        KtModifierList::class.java,
        KtAnnotationEntry::class.java
      ) == null
    }
    return next.node.elementType in joiningTokens ||
        afterModifiers?.text == "get" ||
        afterModifiers?.text == "set"
  }
}

internal fun KtPropertyAccessor.isBodyless() =
    bodyExpression == null &&
    parameterList == null &&
    typeReference == null

private fun PsiElement.isCode() = this !is PsiWhiteSpace &&
    textLength > 0 &&
    PsiTreeUtil.getParentOfType(this, PsiComment::class.java, false) == null
