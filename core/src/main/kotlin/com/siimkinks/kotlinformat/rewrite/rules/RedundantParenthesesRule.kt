package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.parse.isInfixChain
import com.siimkinks.kotlinformat.parse.leaves
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.allBrackets
import com.siimkinks.kotlinformat.rewrite.clashesWithArrow
import com.siimkinks.kotlinformat.rewrite.codeLeafAfter
import com.siimkinks.kotlinformat.rewrite.codeLeafBefore
import com.siimkinks.kotlinformat.rewrite.isListSeparator
import com.siimkinks.kotlinformat.rewrite.isSingleStatementBranch
import com.siimkinks.kotlinformat.rewrite.lineBreaksToSpaces
import com.siimkinks.kotlinformat.rewrite.unnestedLeaves
import com.siimkinks.kotlinformat.rewrite.wordSeparator
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtBlockStringTemplateEntry
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtContainerNode
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectLiteralExpression
import org.jetbrains.kotlin.psi.KtOperationReferenceExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyDelegate
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtScriptInitializer
import org.jetbrains.kotlin.psi.KtThrowExpression
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtWhenConditionInRange
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenEntry
import org.jetbrains.kotlin.psi.KtWhenExpression

internal object RedundantParenthesesRule : Rule {
  override val id = "redundantParentheses"

  private enum class Position {
    DELIMITED,
    VALUE,
    WHEN_CONDITION,
    STATEMENT
  }

  private val keywordNames = (KtTokens.SOFT_KEYWORDS.types + KtTokens.MODIFIER_KEYWORDS.types)
    .filterIsInstance<KtKeywordToken>()
    .map(KtKeywordToken::getValue)
    .toSet()

  private val tryContinuations = setOf("catch", "finally")

  private val declarationContinuations = setOf("get", "set", "by", "where", "constructor")

  override fun edits(file: KtFile): List<TextEdit> {
    val exposed = mutableSetOf<ASTNode>()
    val edits = mutableListOf<TextEdit>()
    for (outer in file.elementsOfType<KtParenthesizedExpression>()) {
      if (
        outer.parent is KtParenthesizedExpression ||
        outer.node.lastChildNode in exposed
      ) {
        continue
      }
      val chain = generateSequence(outer) { it.expression as? KtParenthesizedExpression }
        .toList()
      val content = chain
        .last()
        .expression
        ?: continue
      when {
        outer.isRedundant(content) -> {
          exposed += content.node.unnestedLeaves(allBrackets)
          edits += unwrap(
            outer = outer,
            content = content,
            text = file.text
          )
        }
        chain.size > 1 && !chain[1].hasCommentsAround(content) -> edits += unwrap(
          outer = chain[1],
          content = content,
          text = null
        )
      }
    }
    return edits
  }

  private fun unwrap(
    outer: KtParenthesizedExpression,
    content: KtExpression,
    text: String?
  ): List<TextEdit> {
    val separators = listOf(
      TextEdit(
        start = outer.textRange.startOffset,
        end = content.textRange.startOffset,
        replacement = text
          ?.let {
            wordSeparator(
              text = it,
              index = outer.textRange.startOffset - 1
            )
          }
          .orEmpty()
      ),
      TextEdit(
        start = content.textRange.endOffset,
        end = outer.textRange.endOffset,
        replacement = text
          ?.let {
            wordSeparator(
              text = it,
              index = outer.textRange.endOffset
            )
          }
          .orEmpty()
      )
    )
    return when (text) {
      null -> separators
      else -> separators + content.node.lineBreaksToSpaces(allBrackets)
    }
  }

  private fun KtParenthesizedExpression.isRedundant(
    content: KtExpression
  ): Boolean {
    if (content.isInfixChain()) return false
    val position = position() ?: return false
    val leftEdge = content.leftEdge()
    val plain =
        leftEdge.none { it is KtAnnotatedExpression || it is KtLabeledExpression } &&
        !(content is KtBinaryExpression && content.operationToken in KtTokens.ALL_ASSIGNMENTS) &&
        !hasCommentsAround(content) &&
        content
          .node
          .unnestedLeaves(allBrackets)
          .none { it.psi is PsiComment } &&
        !exposesTypeArguments(content)
    return plain &&
        when (position) {
          Position.DELIMITED -> true
          Position.VALUE -> content.closesBefore(this)
          Position.WHEN_CONDITION -> content.closesBefore(this) &&
              startsStatementSafely(
                content = content,
                leftEdge = leftEdge,
                previous = previousEntryBody(),
                next = null
              )
          Position.STATEMENT -> content.closesBefore(this) &&
              !content.hasOpenResult() &&
              startsStatementSafely(
                content = content,
                leftEdge = leftEdge,
                previous = previousStatement(),
                next = statementSibling(forward = true)
              )
        }
  }

  private fun KtExpression.position(): Position? = when (val parent = parent) {
    is KtValueArgument -> Position.DELIMITED.takeIf { parent !is KtLambdaArgument }
    is KtContainerNode -> when (parent.node.elementType) {
      KtNodeTypes.INDICES,
      KtNodeTypes.CONDITION,
      KtNodeTypes.LOOP_RANGE -> Position.DELIMITED
      KtNodeTypes.THEN,
      KtNodeTypes.ELSE -> Position.STATEMENT
      else -> null
    }
    is KtWhenExpression -> Position.DELIMITED.takeIf { parent.subjectExpression == this }
    is KtWhenConditionWithExpression,
    is KtWhenConditionInRange -> Position.WHEN_CONDITION
    is KtWhenEntry -> Position.STATEMENT.takeIf { parent.expression == this }
    is KtParameter -> Position.DELIMITED.takeIf { parent.defaultValue == this }
    is KtBlockStringTemplateEntry -> Position.DELIMITED
    is KtProperty -> Position.VALUE.takeIf { parent.initializer == this }
    is KtDestructuringDeclaration -> Position.VALUE.takeIf { parent.initializer == this }
    is KtDeclarationWithBody -> Position.VALUE.takeIf { parent !is KtFunctionLiteral && parent.bodyExpression == this }
    is KtBinaryExpression -> Position.VALUE.takeIf {
      parent.operationToken in KtTokens.ALL_ASSIGNMENTS &&
          parent.right == this
    }
    is KtPropertyDelegate,
    is KtReturnExpression,
    is KtThrowExpression -> Position.VALUE
    is KtBlockExpression,
    is KtScriptInitializer -> Position.STATEMENT
    else -> null
  }

  private fun KtParenthesizedExpression.hasCommentsAround(
    content: KtExpression
  ): Boolean = node
    .comments()
    .any {
      !content.textRange.contains(it.textRange)
    }

  private fun KtParenthesizedExpression.exposesTypeArguments(
    content: KtExpression
  ): Boolean {
    val comparisons = content
      .node
      .leaves()
      .filter { it.treeParent.psi is KtOperationReferenceExpression }
      .map { it.elementType }
      .toSet()
    val before = codeLeafBefore()
      ?.takeIf { it.isListSeparator() }
    val after = codeLeafAfter()
      ?.takeIf { it.isListSeparator() }
    val opensBefore = KtTokens.GT in comparisons &&
        before
          ?.parent
          ?.hasAngleBracket { it.textRange.endOffset <= before.textRange.startOffset } == true
    val closesAfter = KtTokens.LT in comparisons &&
        after
          ?.parent
          ?.hasAngleBracket { it.textRange.startOffset >= after.textRange.endOffset } == true
    return opensBefore || closesAfter
  }

  private fun PsiElement.hasAngleBracket(
    inRange: (PsiElement) -> Boolean
  ): Boolean = node
    .leaves()
    .any {
      (it.elementType == KtTokens.LT || it.elementType == KtTokens.GT) &&
          inRange(it.psi)
    }

  private fun KtExpression.closesBefore(
    outer: KtParenthesizedExpression
  ): Boolean {
    val rightEdge = rightEdge()
    val after = outer
      .codeLeafAfter()
      ?: return true
    val next = generateSequence(after, PsiElement::codeLeafAfter)
      .firstOrNull { !it.isSemicolon() }
    val attachesElse = next
          ?.node
          ?.elementType == KtTokens.ELSE_KEYWORD &&
        next
          .codeLeafAfter()
          ?.node
          ?.elementType != KtTokens.ARROW &&
        rightEdge.any { it is KtIfExpression && it.`else` == null }
    val attachesCatch = next
          ?.node
          ?.elementType == KtTokens.IDENTIFIER &&
        next.text in tryContinuations &&
        rightEdge.any { it is KtTryExpression && it.finallyBlock == null }
    val attachesLambda = after.startsLambda() && rightEdge.any { it is KtCallExpression }
    val functionType = after.node.elementType == KtTokens.ARROW &&
        rightEdge.any { it is KtTypeReference && it.clashesWithArrow() }
    return !attachesElse &&
        !attachesCatch &&
        !attachesLambda &&
        !functionType
  }

  private fun PsiElement.startsLambda(): Boolean {
    val start = textRange.startOffset
    return node.elementType == KtTokens.LBRACE ||
        generateSequence(parent, PsiElement::getParent)
          .takeWhile { it.textRange.startOffset == start }
          .any { it.unlabeled() is KtLambdaExpression }
  }

  private fun PsiElement.unlabeled(): PsiElement? = when (this) {
    is KtAnnotatedExpression -> baseExpression?.unlabeled()
    is KtLabeledExpression -> baseExpression?.unlabeled()
    else -> this
  }

  private fun KtParenthesizedExpression.startsStatementSafely(
    content: KtExpression,
    leftEdge: List<PsiElement>,
    previous: PsiElement?,
    next: PsiElement?
  ): Boolean {
    val first = leftEdge.last()
    val function = leftEdge.firstNotNullOfOrNull { it as? KtNamedFunction }
    val keyword = first.text.takeIf {
      first.node.elementType == KtTokens.IDENTIFIER &&
          it in keywordNames
    }
    val afterKeyword = when (content) {
      is KtNameReferenceExpression -> codeLeafAfter()
      else -> first.codeLeafAfter()
    }
    ?.node
    ?.elementType
    val continuesPrevious = keyword != null &&
        when {
          previous is KtClassOrObject -> true
          previous is KtDeclaration -> keyword in declarationContinuations ||
              content is KtNameReferenceExpression ||
              afterKeyword == KtTokens.IDENTIFIER ||
              afterKeyword == KtTokens.AT
          keyword in tryContinuations -> previous
            ?.unwrapped()
            ?.rightEdge()
            .orEmpty()
            .any { it is KtTryExpression }
          else -> false
        }
    val modifiesNext = keyword != null &&
        content is KtNameReferenceExpression &&
        next?.leftEdge()
          .orEmpty()
          .any { it is KtDeclaration || it is KtObjectLiteralExpression }
    return first.node.elementType != KtTokens.LBRACE &&
        !continuesPrevious &&
        !modifiesNext &&
        (
          function == null ||
          (function == content && function.nameIdentifier == null)
        )
  }

  private fun PsiElement.unwrapped(): PsiElement? = when (this) {
    is KtScriptInitializer -> body?.unwrapped()
    is KtParenthesizedExpression -> expression?.unwrapped()
    else -> this
  }

  private fun KtExpression.hasOpenResult(): Boolean = when (this) {
    is KtIfExpression -> `else` == null ||
        then?.hasOpenResult() == true ||
        `else`?.hasOpenResult() == true
    is KtWhenExpression -> elseExpression == null ||
        entries.any { it.expression?.hasOpenResult() == true }
    is KtTryExpression -> tryBlock.hasOpenResult() ||
        catchClauses.any { it.catchBody?.hasOpenResult() == true }
    is KtBlockExpression -> statements
      .lastOrNull()
      ?.hasOpenResult() == true
    is KtAnnotatedExpression -> baseExpression?.hasOpenResult() == true
    is KtLabeledExpression -> baseExpression?.hasOpenResult() == true
    else -> false
  }

  private fun PsiElement.statementSibling(
    forward: Boolean
  ): PsiElement? {
    val step = when {
      forward -> PsiElement::getNextSibling
      else -> PsiElement::getPrevSibling
    }
    val statement = parent as? KtScriptInitializer ?: this
    val sibling = generateSequence(step(statement), step)
      .firstOrNull { it !is PsiWhiteSpace && it !is PsiComment && !it.isSemicolon() }
    return when (sibling) {
      is KtScriptInitializer -> sibling.body
      is KtExpression -> sibling
      else -> null
    }
  }

  private fun PsiElement.previousStatement(): PsiElement? {
    val candidates = generateSequence(statementSibling(forward = false)) { statement ->
      statement
        .statementSibling(forward = false)
        .takeIf {
          statement.isKeywordName()
        }
    }
    return candidates.firstOrNull { !it.isKeywordName() }
  }

  private fun PsiElement.isKeywordName(): Boolean = (unwrapped() as? KtNameReferenceExpression)
    ?.getReferencedName() in keywordNames

  private fun KtParenthesizedExpression.previousEntryBody(): PsiElement? {
    val entry = parent.parent as? KtWhenEntry ?: return null
    if (entry.conditions.firstOrNull() != parent) return null
    return PsiTreeUtil
      .getPrevSiblingOfType(entry, KtWhenEntry::class.java)
      ?.expression
  }

  private fun PsiElement.isSemicolon() = node.elementType == KtTokens.SEMICOLON

  private fun PsiElement.leftEdge(): List<PsiElement> = generateSequence(this) { element ->
    generateSequence(element.firstChild, PsiElement::getNextSibling)
      .firstOrNull { it !is PsiWhiteSpace && it !is PsiComment }
  }
  .toList()

  private fun PsiElement.rightEdge(): List<PsiElement> = generateSequence(this) { element ->
    when {
      element is KtBlockExpression && element.isSingleStatementBranch() -> element.statements.single()
      else -> generateSequence(
        element.lastChild,
        PsiElement::getPrevSibling
      )
      .firstOrNull { it !is PsiWhiteSpace && it !is PsiComment && !it.isSemicolon() }
    }
  }
  .toList()
}
