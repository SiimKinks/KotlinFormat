package com.siimkinks.kotlinformat.layout

import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBackingField
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtQualifiedExpression

internal fun ASTNode.isTrailingLambdaOfCallWithOneArgument(): Boolean {
  val call = generateSequence(treeParent, ASTNode::getTreeParent).first { it.psi is KtCallExpression }
  return (call.psi as KtCallExpression).valueArgumentList?.arguments.orEmpty().size <= 1
}

internal fun ASTNode.wrappedOperand(): ASTNode? {
  val children = significantChildren()
  val wraps = when (psi) {
    is KtBinaryExpressionWithTypeRHS -> children.size == 3 && children[1].text in setOf("as", "as?")
    is KtPostfixExpression -> children.size == 2 && children[1].text == "!!"
    else -> false
  }
  return children.first().takeIf { wraps }
}

internal fun ASTNode.unwrappedBody(): ASTNode? = generateSequence(wrappedOperand(), ASTNode::wrappedOperand)
  .lastOrNull()
  ?.takeIf { it.psi is KtCallExpression || it.psi is KtQualifiedExpression }

internal fun ASTNode.leftmostOperand(): ASTNode = when (psi) {
  is KtBinaryExpression -> significantChildren()
    .first()
    .leftmostOperand()
  else -> this
}

internal fun ASTNode.startsInitializer(): Boolean = when (treeParent.psi) {
  is KtBinaryExpression -> treeParent.significantChildren().first() == this && treeParent.startsInitializer()
  is KtNamedFunction, is KtProperty, is KtPropertyAccessor, is KtBackingField, is KtDestructuringDeclaration ->
    generateSequence(treePrev, ASTNode::getTreePrev)
      .firstOrNull { !it.isWhitespace && !it.isComment }
      ?.elementType == KtTokens.EQ
  else -> false
}

internal fun List<ASTNode>.operatorIndex(): Int {
  val operator = indexOfFirst { it.elementType == KtNodeTypes.OPERATION_REFERENCE }
  val supported = operator >= 1 && size >= operator + 2 && !first().isComment && !last().isComment &&
    subList(1, size - 1).all { it.isComment || it == this[operator] }
  return when {
    supported -> operator
    else -> -1
  }
}

internal fun ASTNode.childList(): List<ASTNode> = generateSequence(firstChildNode, ASTNode::getTreeNext).toList()

internal val ASTNode.isWhitespace get() = elementType == TokenType.WHITE_SPACE

internal val enumEntryTerminators = setOf(KtTokens.COMMA, KtTokens.SEMICOLON)

private val fullFormEntryTokens = setOf(KtTokens.VAL_KEYWORD, KtTokens.VAR_KEYWORD, KtTokens.EQ)

internal val KtDestructuringDeclaration.isParenthesizedNames
  get() = node.findChildByType(KtTokens.LPAR) != null &&
    entries.none { entry -> entry.node.childList().any { it.elementType in fullFormEntryTokens } }

internal fun ASTNode.endsEmptyEnumEntries() = elementType == KtTokens.SEMICOLON &&
  (treeParent.treeParent?.psi as? KtClass)?.isEnum() == true &&
  generateSequence(treePrev, ASTNode::getTreePrev).none { it.psi is KtDeclaration }

internal fun List<ASTNode>.enumEntryCodeSize() = indexOfLast { !it.isWhitespace && !it.isComment && it.textLength > 0 } + 1

internal fun ASTNode.significantChildren() = childList().filterNot { it.isWhitespace || it.textLength == 0 }

internal val ASTNode.isComment get() = psi is PsiComment

internal fun ASTNode.precedesAccessor() = nextCode()?.psi.let { it is KtPropertyAccessor || it is KtBackingField }

internal fun ASTNode.followsEquals(): Boolean {
  val owner = treeParent.psi
  val declaration = owner is KtNamedFunction || owner is KtProperty || owner is KtPropertyAccessor ||
    owner is KtBackingField || owner is KtDestructuringDeclaration
  val previous = generateSequence(treePrev, ASTNode::getTreePrev).firstOrNull { !it.isWhitespace && !it.isComment }
  return declaration && previous?.elementType == KtTokens.EQ
}

internal fun ASTNode.hasWhitespaceInside(): Boolean = childList().any { it.isWhitespace || it.isComment || it.hasWhitespaceInside() }

internal fun ASTNode.nextCode() = generateSequence(treeNext, ASTNode::getTreeNext).firstOrNull { !it.isWhitespace && !it.isComment }

internal fun ASTNode.nextSignificant() = generateSequence(treeNext, ASTNode::getTreeNext).firstOrNull {
  !it.isWhitespace && it.textLength > 0
}

internal fun ASTNode.previousSignificant() = generateSequence(treePrev, ASTNode::getTreePrev).firstOrNull {
  !it.isWhitespace && it.textLength > 0
}

internal val ASTNode.hasLineBreakBefore get() = treePrev?.let { it.isWhitespace && '\n' in it.text } == true

internal val ASTNode.startsLine
  get() = generateSequence(PsiTreeUtil.prevLeaf(psi), PsiTreeUtil::prevLeaf)
    .firstOrNull { it.textLength > 0 }
    .let { it == null || it is PsiWhiteSpace && '\n' in it.text }

internal fun String.indentLength() = takeWhile { it == ' ' || it == '\t' }.length

internal fun ASTNode.isLongLambdaCall(): Boolean {
  val call = psi as? KtCallExpression ?: return false
  val name = (call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() ?: return false
  return call.lambdaArguments.isNotEmpty() && name.length > SHORT_LAMBDA_CALL_NAME
}

internal val typePunctuation = setOf(KtTokens.DOT, KtTokens.LPAR, KtTokens.RPAR, KtTokens.QUEST)

internal const val SHORT_SIGNATURE = 65
internal const val SHORT_LAMBDA_CALL_NAME = 10
internal const val SHORT_WHEN_CONDITION = 25

internal fun Doc.endsWithBraceLine() = lastParts()
  .take(2)
  .toList() == listOf(text("}"), Doc.HardLine)

private fun Doc.lastParts(): Sequence<Doc> = when (this) {
  is Doc.Concat -> parts
    .asReversed()
    .asSequence()
    .flatMap(Doc::lastParts)
  is Doc.Indent -> doc.lastParts()
  is Doc.AtLineIndent -> doc.lastParts()
  is Doc.AtColumn -> doc.lastParts()
  is Doc.Group -> doc.lastParts()
  else -> sequenceOf(this)
}

internal fun Doc.flatWidth(): Int? = when (this) {
  is Doc.Text -> text.length
  is Doc.Verbatim -> text.length.takeUnless { '\n' in text }
  is Doc.Line -> flat.length
  is Doc.IfBreak, is Doc.Mark -> 0
  Doc.HardLine -> null
  is Doc.Indent -> doc.flatWidth()
  is Doc.AtLineIndent -> doc.flatWidth()
  is Doc.AtColumn -> doc.flatWidth()
  is Doc.Concat -> parts.fold(0 as Int?) { total, part -> total?.let { sum -> part.flatWidth()?.let(sum::plus) } }
  is Doc.IfShortLine -> shortDoc.flatWidth()
  is Doc.ShortFirstLine -> doc.flatWidth()
  is Doc.IfFits -> flatDoc.flatWidth()
  is Doc.IfGroupBreaks -> flatDoc.flatWidth()
  is Doc.IfBrokenSince -> flatDoc.flatWidth()
  is Doc.Group -> doc.flatWidth()
}

internal const val ADDITIVE = 2
internal const val RANGE = 3

internal val ASTNode.hasLineBreakAfter get() = treeNext?.let { it.isWhitespace && '\n' in it.text } == true

/** A `/* … */` comment with code on both sides on the same line. */
internal val ASTNode.isInlineComment
  get() = elementType == KtTokens.BLOCK_COMMENT && '\n' !in text && !hasLineBreakBefore && !hasLineBreakAfter

internal val ASTNode.leadsItem
  get() = elementType == KtTokens.BLOCK_COMMENT && '\n' !in text && !hasLineBreakAfter

internal val ASTNode.endsWithLineComment
  get() = generateSequence(this, ASTNode::getLastChildNode)
    .last()
    .elementType == KtTokens.EOL_COMMENT

internal val logicalOperators = setOf(KtTokens.ANDAND, KtTokens.OROR)
