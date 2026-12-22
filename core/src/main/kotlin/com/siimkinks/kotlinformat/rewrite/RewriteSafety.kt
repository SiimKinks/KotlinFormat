package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.parse.leaves
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtArrayAccessExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpressionWithTypeRHS
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtClassOrObject
import com.siimkinks.kotlinformat.syntax.KtCollectionLiteralExpression
import com.siimkinks.kotlinformat.syntax.KtConstantExpression
import com.siimkinks.kotlinformat.syntax.KtContainerNodeForControlStructureBody
import com.siimkinks.kotlinformat.syntax.KtDoubleColonExpression
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtIsExpression
import com.siimkinks.kotlinformat.syntax.KtLambdaExpression
import com.siimkinks.kotlinformat.syntax.KtNamedDeclaration
import com.siimkinks.kotlinformat.syntax.KtObjectLiteralExpression
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.KtPostfixExpression
import com.siimkinks.kotlinformat.syntax.KtPrefixExpression
import com.siimkinks.kotlinformat.syntax.KtQualifiedExpression
import com.siimkinks.kotlinformat.syntax.KtSimpleNameExpression
import com.siimkinks.kotlinformat.syntax.KtStringTemplateExpression
import com.siimkinks.kotlinformat.syntax.KtSuperExpression
import com.siimkinks.kotlinformat.syntax.KtThisExpression
import com.siimkinks.kotlinformat.syntax.KtTryExpression
import com.siimkinks.kotlinformat.syntax.KtTypeAlias
import com.siimkinks.kotlinformat.syntax.KtTypeParameter
import com.siimkinks.kotlinformat.syntax.KtTypeReference
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import com.siimkinks.kotlinformat.syntax.firstChild
import com.siimkinks.kotlinformat.syntax.nextLeaf
import com.siimkinks.kotlinformat.syntax.prevLeaf
import org.jetbrains.kotlin.com.intellij.psi.tree.TokenSet
import org.jetbrains.kotlin.lexer.KtTokens

internal fun SyntaxNode.codeLeafBefore(): SyntaxNode? = generateSequence(prevLeaf()) { it.prevLeaf() }
  .firstOrNull { it.isCode() && !it.isBranchBrace() }

internal fun SyntaxNode.codeLeafAfter(): SyntaxNode? = generateSequence(nextLeaf()) { it.nextLeaf() }
  .firstOrNull { it.isCode() && !it.isBranchBrace() }

private fun SyntaxNode.isCode() = this !is WhiteSpace && textLength > 0 && this !is Comment

private fun SyntaxNode.isBranchBrace() =
    (elementType == KtTokens.LBRACE || elementType == KtTokens.RBRACE) &&
    (parent as? KtBlockExpression)?.isSingleStatementBranch() == true

internal fun KtBlockExpression.isSingleStatementBranch(): Boolean =
    parent is KtContainerNodeForControlStructureBody &&
    parent?.parent is KtIfExpression &&
    statements.size == 1

private val braces = TokenSet.create(KtTokens.LBRACE, KtTokens.RBRACE)

private val openingBrackets = TokenSet.create(KtTokens.LPAR, KtTokens.LBRACKET, KtTokens.LBRACE)

internal val allBrackets = TokenSet.orSet(
  openingBrackets,
  TokenSet.create(KtTokens.RPAR, KtTokens.RBRACKET, KtTokens.RBRACE)
)

internal fun SyntaxNode.unnestedLeaves(
  brackets: TokenSet = braces
): List<SyntaxNode> {
  var depth = 0
  return leavesOutsideStrings()
    .filter { leaf ->
      if (leaf.elementType in brackets) {
        if (leaf.elementType in openingBrackets) depth++ else depth--
      }
      depth == 0
    }
    .toList()
}

internal fun SyntaxNode.lineBreaksToSpaces(
  brackets: TokenSet = braces
): List<TextEdit> = unnestedLeaves(brackets)
  .filter { it is WhiteSpace && '\n' in it.text }
  .map {
    TextEdit(
      start = it.startOffset,
      end = it.startOffset + it.textLength,
      replacement = " "
    )
  }

private fun SyntaxNode.leavesOutsideStrings(): Sequence<SyntaxNode> = when {
  this is KtStringTemplateExpression -> emptySequence()
  firstChild == null || this is Comment -> sequenceOf(this)
  else -> generateSequence(firstChild) { it.nextSibling }
    .flatMap { it.leavesOutsideStrings() }
}

internal fun KtTypeReference.clashesWithArrow(): Boolean =
    text.endsWith(")") ||
    this
      .leaves()
      .any { it.elementType == KtTokens.ARROW }

internal fun KtExpression.hasAngleBrackets(): Boolean = this
  .leaves()
  .any { it.elementType == KtTokens.LT || it.elementType == KtTokens.GT }

internal fun SyntaxNode?.isListSeparator(): Boolean =
    this?.elementType == KtTokens.COMMA ||
    this?.elementType == KtTokens.ARROW

internal fun wordSeparator(
  text: String,
  index: Int
): String = when {
  text.getOrNull(index)
    ?.let { it.isLetterOrDigit() || it == '_' } == true -> " "
  else -> ""
}

internal fun KtExpression.isClosedOnTheRight(): Boolean = when (this) {
  is KtBinaryExpression -> right?.isClosedOnTheRight() == true
  is KtPrefixExpression -> baseExpression?.isClosedOnTheRight() == true
  is KtIsExpression,
  is KtBinaryExpressionWithTypeRHS,
  is KtPostfixExpression,
  is KtQualifiedExpression,
  is KtCallExpression,
  is KtArrayAccessExpression,
  is KtParenthesizedExpression,
  is KtSimpleNameExpression,
  is KtConstantExpression,
  is KtStringTemplateExpression,
  is KtThisExpression,
  is KtSuperExpression,
  is KtWhenExpression,
  is KtLambdaExpression,
  is KtObjectLiteralExpression,
  is KtTryExpression,
  is KtDoubleColonExpression,
  is KtCollectionLiteralExpression -> true
  else -> false
}

internal fun KtFile.shadows(
  name: String,
  fqName: String
): Boolean {
  val declares = this
    .elementsOfType<KtNamedDeclaration>()
    .any {
      it.name == name &&
          (
            it is KtClassOrObject ||
            it is KtTypeAlias ||
            it is KtTypeParameter
          )
    }
  val imports = importDirectives.any { it.importedName == name && it.importedFqName != fqName }
  return declares || imports
}
