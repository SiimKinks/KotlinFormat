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
  val call = generateSequence(treeParent, ASTNode::getTreeParent)
    .first { it.psi is KtCallExpression }
  return (call.psi as KtCallExpression)
    .valueArgumentList
    ?.arguments
    .orEmpty()
    .size <= 1
}

internal fun ASTNode.wrappedOperand(): ASTNode? {
  val psi = psi
  if (
    psi !is KtBinaryExpressionWithTypeRHS &&
    psi !is KtPostfixExpression
  ) {
    return null
  }
  val children = significantChildren()
  val wraps = when (psi) {
    is KtBinaryExpressionWithTypeRHS -> children.size == 3 &&
        children[1].text.let { it == "as" || it == "as?" }
    else -> children.size == 2 && children[1].text == "!!"
  }
  return children
    .first()
    .takeIf { wraps }
}

internal fun ASTNode.unwrappedBody(): ASTNode? = generateSequence(
  wrappedOperand(),
  ASTNode::wrappedOperand
)
.lastOrNull()
?.takeIf { it.psi is KtCallExpression || it.psi is KtQualifiedExpression }

internal fun ASTNode.leftmostOperand(): ASTNode = when (psi) {
  is KtBinaryExpression -> significantChildren()
    .first()
    .leftmostOperand()
  else -> this
}

internal fun ASTNode.startsInitializer(): Boolean = when (treeParent.psi) {
  is KtBinaryExpression -> treeParent
        .significantChildren()
        .first() == this &&
      treeParent.startsInitializer()
  else -> followsEquals()
}

internal fun List<ASTNode>.operatorIndex(): Int {
  val operator = indexOfFirst { it.elementType == KtNodeTypes.OPERATION_REFERENCE }
  val supported = operator >= 1 &&
      size >= operator + 2 &&
      !first().isComment &&
      !last().isComment &&
      subList(1, size - 1)
        .all { it.isComment || it == this[operator] }
  return when {
    supported -> operator
    else -> -1
  }
}

internal fun ASTNode.childList(): List<ASTNode> = getChildren(null)
  .asList()

internal val ASTNode.isWhitespace get() = elementType == TokenType.WHITE_SPACE

internal val enumEntryTerminators = setOf(KtTokens.COMMA, KtTokens.SEMICOLON)

private val fullFormEntryTokens = setOf(KtTokens.VAL_KEYWORD, KtTokens.VAR_KEYWORD, KtTokens.EQ)

internal val KtDestructuringDeclaration.isParenthesizedNames get() =
    node.findChildByType(KtTokens.LPAR) != null &&
    entries.none { entry ->
      entry
        .node
        .childList()
        .any { it.elementType in fullFormEntryTokens }
    }

internal fun ASTNode.endsEmptyEnumEntries(): Boolean {
  if (
    elementType != KtTokens.SEMICOLON ||
    (treeParent.treeParent?.psi as? KtClass)?.isEnum() != true
  ) {
    return false
  }
  var previous = treePrev
  while (previous != null) {
    if (previous.psi is KtDeclaration) return false
    previous = previous.treePrev
  }
  return true
}

internal fun List<ASTNode>.enumEntryCodeSize() = indexOfLast {
      !it.isWhitespace &&
          !it.isComment &&
          it.textLength > 0
    } +
    1

internal fun ASTNode.significantChildren(): List<ASTNode> {
  val children = ArrayList<ASTNode>()
  var child = firstChildNode
  while (child != null) {
    if (!child.isWhitespace && child.textLength > 0) {
      children += child
    }
    child = child.treeNext
  }
  return children
}

internal val ASTNode.isComment get() = psi is PsiComment

internal fun ASTNode.precedesAccessor() = nextCode()
  ?.psi
  .let { it is KtPropertyAccessor || it is KtBackingField }

internal fun ASTNode.followsEquals(): Boolean = when (treeParent.psi) {
  is KtNamedFunction,
  is KtProperty,
  is KtPropertyAccessor,
  is KtBackingField,
  is KtDestructuringDeclaration -> {
    var previous = treePrev
    while (previous != null && (previous.isWhitespace || previous.isComment)) {
      previous = previous.treePrev
    }
    previous?.elementType == KtTokens.EQ
  }
  else -> false
}

internal fun ASTNode.hasWhitespaceInside(): Boolean {
  var child = firstChildNode
  while (child != null) {
    if (
      child.isWhitespace ||
      child.isComment ||
      child.hasWhitespaceInside()
    ) {
      return true
    }
    child = child.treeNext
  }
  return false
}

internal fun ASTNode.nextCode(): ASTNode? {
  var next = treeNext
  while (next != null && (next.isWhitespace || next.isComment)) {
    next = next.treeNext
  }
  return next
}

internal fun ASTNode.nextSignificant(): ASTNode? {
  var next = treeNext
  while (next != null && (next.isWhitespace || next.textLength == 0)) {
    next = next.treeNext
  }
  return next
}

internal fun ASTNode.previousSignificant(): ASTNode? {
  var previous = treePrev
  while (
    previous != null &&
    (previous.isWhitespace || previous.textLength == 0)
  ) {
    previous = previous.treePrev
  }
  return previous
}

internal val ASTNode.hasLineBreakBefore get() = treePrev?.let { it.isWhitespace && '\n' in it.text } == true

internal val ASTNode.startsLine: Boolean
  get() {
    var leaf = PsiTreeUtil.prevLeaf(psi)
    while (leaf != null && leaf.textLength == 0) {
      leaf = PsiTreeUtil.prevLeaf(leaf)
    }
    return leaf == null || (leaf is PsiWhiteSpace && '\n' in leaf.text)
  }

internal fun String.indentLength() = takeWhile { it == ' ' || it == '\t' }.length

internal fun ASTNode.isLongLambdaCall(): Boolean {
  val call = psi as? KtCallExpression ?: return false
  val name = (call.calleeExpression as? KtNameReferenceExpression)
    ?.getReferencedName()
    ?: return false
  return call.lambdaArguments.isNotEmpty() &&
      name.length > SHORT_LAMBDA_CALL_NAME
}

internal val typePunctuation = setOf(KtTokens.DOT, KtTokens.LPAR, KtTokens.RPAR, KtTokens.QUEST)

internal const val SHORT_SIGNATURE = 65
internal const val NESTED_CALL = 60
internal const val SHORT_IF = 65
internal const val SHORT_LAMBDA_CALL_NAME = 10
internal const val VERY_SHORT = 25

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
  is Doc.IfBreak,
  is Doc.Mark -> 0
  is Doc.HardLine -> null
  is Doc.Indent -> doc.flatWidth()
  is Doc.AtLineIndent -> doc.flatWidth()
  is Doc.AtColumn -> doc.flatWidth()
  is Doc.Concat -> parts.fold(0 as Int?) { total, part ->
    total?.let { sum ->
      part.flatWidth()
        ?.let(sum::plus)
    }
  }
  is Doc.IfShortLine -> shortDoc.flatWidth()
  is Doc.ShortFirstLine -> doc.flatWidth()
  is Doc.IfFits -> flatDoc.flatWidth()
  is Doc.IfGroupBreaks -> flatDoc.flatWidth()
  is Doc.IfBrokenSince -> flatDoc.flatWidth()
  is Doc.Group -> doc.flatWidth()
}

internal const val ADDITIVE = 2
internal const val RANGE = 3
internal const val INFIX = 4

internal val ASTNode.hasLineBreakAfter get() = treeNext?.let { it.isWhitespace && '\n' in it.text } == true

/** A `/* … */` comment with code on both sides on the same line. */
internal val ASTNode.isInlineComment get() =
    elementType == KtTokens.BLOCK_COMMENT &&
    '\n' !in text &&
    !hasLineBreakBefore &&
    !hasLineBreakAfter

internal val ASTNode.leadsItem get() =
    elementType == KtTokens.BLOCK_COMMENT &&
    '\n' !in text &&
    !hasLineBreakAfter

internal val ASTNode.endsWithLineComment: Boolean
  get() {
    var last = this
    while (true) {
      last = last.lastChildNode ?: return last.elementType == KtTokens.EOL_COMMENT
    }
  }

internal val logicalOperators = setOf(KtTokens.ANDAND, KtTokens.OROR)
