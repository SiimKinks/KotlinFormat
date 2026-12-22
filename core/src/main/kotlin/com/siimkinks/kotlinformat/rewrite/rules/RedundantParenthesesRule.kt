package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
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
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtBlockStringTemplateEntry
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtClassOrObject
import com.siimkinks.kotlinformat.syntax.KtContainerNode
import com.siimkinks.kotlinformat.syntax.KtDeclaration
import com.siimkinks.kotlinformat.syntax.KtDeclarationWithBody
import com.siimkinks.kotlinformat.syntax.KtDestructuringDeclaration
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtFunctionLiteral
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.KtLambdaArgument
import com.siimkinks.kotlinformat.syntax.KtLambdaExpression
import com.siimkinks.kotlinformat.syntax.KtNameReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtNamedFunction
import com.siimkinks.kotlinformat.syntax.KtObjectLiteralExpression
import com.siimkinks.kotlinformat.syntax.KtOperationReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtParameter
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.KtProperty
import com.siimkinks.kotlinformat.syntax.KtPropertyDelegate
import com.siimkinks.kotlinformat.syntax.KtReturnExpression
import com.siimkinks.kotlinformat.syntax.KtScriptInitializer
import com.siimkinks.kotlinformat.syntax.KtThrowExpression
import com.siimkinks.kotlinformat.syntax.KtTryExpression
import com.siimkinks.kotlinformat.syntax.KtTypeReference
import com.siimkinks.kotlinformat.syntax.KtValueArgument
import com.siimkinks.kotlinformat.syntax.KtWhenConditionInRange
import com.siimkinks.kotlinformat.syntax.KtWhenConditionWithExpression
import com.siimkinks.kotlinformat.syntax.KtWhenEntry
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import com.siimkinks.kotlinformat.syntax.prevSiblingOfType
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens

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
    val exposed = mutableSetOf<SyntaxNode>()
    val edits = mutableListOf<TextEdit>()
    for (outer in file.elementsOfType<KtParenthesizedExpression>()) {
      if (
        outer.parent is KtParenthesizedExpression ||
        outer.lastChild in exposed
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
          exposed += content.unnestedLeaves(allBrackets)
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
      else -> separators + content.lineBreaksToSpaces(allBrackets)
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
          .unnestedLeaves(allBrackets)
          .none { it is Comment } &&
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
    is KtContainerNode -> when (parent.elementType) {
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
  ): Boolean = this
    .comments()
    .any {
      !content.textRange.contains(it.textRange)
    }

  private fun KtParenthesizedExpression.exposesTypeArguments(
    content: KtExpression
  ): Boolean {
    val comparisons = content
      .leaves()
      .filter { it.parent is KtOperationReferenceExpression }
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

  private fun SyntaxNode.hasAngleBracket(
    inRange: (SyntaxNode) -> Boolean
  ): Boolean = this
    .leaves()
    .any {
      (it.elementType == KtTokens.LT || it.elementType == KtTokens.GT) &&
          inRange(it)
    }

  private fun KtExpression.closesBefore(
    outer: KtParenthesizedExpression
  ): Boolean {
    val rightEdge = rightEdge()
    val after = outer
      .codeLeafAfter()
      ?: return true
    val next = generateSequence(after, SyntaxNode::codeLeafAfter)
      .firstOrNull { !it.isSemicolon() }
    val attachesElse = next?.elementType == KtTokens.ELSE_KEYWORD &&
        next
          .codeLeafAfter()
          ?.elementType != KtTokens.ARROW &&
        rightEdge.any { it is KtIfExpression && it.`else` == null }
    val attachesCatch = next?.elementType == KtTokens.IDENTIFIER &&
        next.text in tryContinuations &&
        rightEdge.any { it is KtTryExpression && it.finallyBlock == null }
    val attachesLambda = after.startsLambda() && rightEdge.any { it is KtCallExpression }
    val functionType = after.elementType == KtTokens.ARROW &&
        rightEdge.any { it is KtTypeReference && it.clashesWithArrow() }
    return !attachesElse &&
        !attachesCatch &&
        !attachesLambda &&
        !functionType
  }

  private fun SyntaxNode.startsLambda(): Boolean {
    val start = textRange.startOffset
    return elementType == KtTokens.LBRACE ||
        generateSequence(parent, SyntaxNode::parent)
          .takeWhile { it.textRange.startOffset == start }
          .any { it.unlabeled() is KtLambdaExpression }
  }

  private fun SyntaxNode.unlabeled(): SyntaxNode? = when (this) {
    is KtAnnotatedExpression -> baseExpression?.unlabeled()
    is KtLabeledExpression -> baseExpression?.unlabeled()
    else -> this
  }

  private fun KtParenthesizedExpression.startsStatementSafely(
    content: KtExpression,
    leftEdge: List<SyntaxNode>,
    previous: SyntaxNode?,
    next: SyntaxNode?
  ): Boolean {
    val first = leftEdge.last()
    val function = leftEdge.firstNotNullOfOrNull { it as? KtNamedFunction }
    val keyword = first.text.takeIf { first.elementType == KtTokens.IDENTIFIER && it in keywordNames }
    val afterKeyword = when (content) {
      is KtNameReferenceExpression -> codeLeafAfter()
      else -> first.codeLeafAfter()
    }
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
    return first.elementType != KtTokens.LBRACE &&
        !continuesPrevious &&
        !modifiesNext &&
        (
          function == null ||
          (function == content && function.nameIdentifier == null)
        )
  }

  private fun SyntaxNode.unwrapped(): SyntaxNode? = when (this) {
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

  private fun SyntaxNode.statementSibling(
    forward: Boolean
  ): SyntaxNode? {
    val step = when {
      forward -> SyntaxNode::nextSibling
      else -> SyntaxNode::prevSibling
    }
    val statement = parent as? KtScriptInitializer ?: this
    val sibling = generateSequence(step(statement), step)
      .firstOrNull { it !is WhiteSpace && it !is Comment && !it.isSemicolon() }
    return when (sibling) {
      is KtScriptInitializer -> sibling.body
      is KtExpression -> sibling
      else -> null
    }
  }

  private fun SyntaxNode.previousStatement(): SyntaxNode? {
    val candidates = generateSequence(statementSibling(forward = false)) { statement ->
      statement
        .statementSibling(forward = false)
        .takeIf {
          statement.isKeywordName()
        }
    }
    return candidates.firstOrNull { !it.isKeywordName() }
  }

  private fun SyntaxNode.isKeywordName(): Boolean = (unwrapped() as? KtNameReferenceExpression)
    ?.referencedName in keywordNames

  private fun KtParenthesizedExpression.previousEntryBody(): SyntaxNode? {
    val entry = parent?.parent as? KtWhenEntry ?: return null
    if (entry.conditions.firstOrNull() != parent) return null
    return entry
      .prevSiblingOfType<KtWhenEntry>()
      ?.expression
  }

  private fun SyntaxNode.isSemicolon() = elementType == KtTokens.SEMICOLON

  private fun SyntaxNode.leftEdge(): List<SyntaxNode> = generateSequence(this) { element ->
    generateSequence(element.firstChild, SyntaxNode::nextSibling)
      .firstOrNull { it !is WhiteSpace && it !is Comment }
  }
  .toList()

  private fun SyntaxNode.rightEdge(): List<SyntaxNode> = generateSequence(this) { element ->
    when {
      element is KtBlockExpression && element.isSingleStatementBranch() -> element.statements.single()
      else -> generateSequence(
        element.lastChild,
        SyntaxNode::prevSibling
      )
      .firstOrNull { it !is WhiteSpace && it !is Comment && !it.isSemicolon() }
    }
  }
  .toList()
}
