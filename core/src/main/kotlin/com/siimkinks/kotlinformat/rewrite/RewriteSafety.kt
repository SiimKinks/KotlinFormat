package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.parse.leaves
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.tree.TokenSet
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtCollectionLiteralExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtContainerNodeForControlStructureBody
import org.jetbrains.kotlin.psi.KtDoubleColonExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtObjectLiteralExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtSimpleNameExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtSuperExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtTypeAlias
import org.jetbrains.kotlin.psi.KtTypeParameter
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtWhenExpression

internal fun PsiElement.codeLeafBefore(): PsiElement? = generateSequence(PsiTreeUtil.prevLeaf(this)) {
  PsiTreeUtil.prevLeaf(it)
}
.firstOrNull { it.isCode() && !it.isBranchBrace() }

internal fun PsiElement.codeLeafAfter(): PsiElement? = generateSequence(PsiTreeUtil.nextLeaf(this)) {
  PsiTreeUtil.nextLeaf(it)
}
.firstOrNull { it.isCode() && !it.isBranchBrace() }

private fun PsiElement.isCode() = this !is PsiWhiteSpace &&
    textLength > 0 &&
    PsiTreeUtil.getParentOfType(this, PsiComment::class.java, false) == null

private fun PsiElement.isBranchBrace() =
    (node.elementType == KtTokens.LBRACE || node.elementType == KtTokens.RBRACE) &&
    (parent as? KtBlockExpression)?.isSingleStatementBranch() == true

internal fun KtBlockExpression.isSingleStatementBranch(): Boolean =
    parent is KtContainerNodeForControlStructureBody &&
    parent.parent is KtIfExpression &&
    statements.size == 1

private val braces = TokenSet.create(KtTokens.LBRACE, KtTokens.RBRACE)

private val openingBrackets = TokenSet.create(KtTokens.LPAR, KtTokens.LBRACKET, KtTokens.LBRACE)

internal val allBrackets = TokenSet.orSet(
  openingBrackets,
  TokenSet.create(KtTokens.RPAR, KtTokens.RBRACKET, KtTokens.RBRACE)
)

internal fun ASTNode.unnestedLeaves(
  brackets: TokenSet = braces
): List<ASTNode> {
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

internal fun ASTNode.lineBreaksToSpaces(
  brackets: TokenSet = braces
): List<TextEdit> = unnestedLeaves(brackets)
  .filter { it.psi is PsiWhiteSpace && '\n' in it.text }
  .map {
    TextEdit(
      start = it.startOffset,
      end = it.startOffset + it.textLength,
      replacement = " "
    )
  }

private fun ASTNode.leavesOutsideStrings(): Sequence<ASTNode> = when {
  psi is KtStringTemplateExpression -> emptySequence()
  firstChildNode == null || psi is PsiComment -> sequenceOf(this)
  else -> generateSequence(firstChildNode) { it.treeNext }
    .flatMap { it.leavesOutsideStrings() }
}

internal fun KtTypeReference.clashesWithArrow(): Boolean =
    text.endsWith(")") ||
    node
      .leaves()
      .any { it.elementType == KtTokens.ARROW }

internal fun KtExpression.hasAngleBrackets(): Boolean = node
  .leaves()
  .any { it.elementType == KtTokens.LT || it.elementType == KtTokens.GT }

internal fun PsiElement?.isListSeparator(): Boolean = this
      ?.node
      ?.elementType == KtTokens.COMMA ||
    this
      ?.node
      ?.elementType == KtTokens.ARROW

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
  val imports = importDirectives.any {
    it.importedName?.asString() == name &&
        it.importedFqName?.asString() != fqName
  }
  return declares || imports
}
