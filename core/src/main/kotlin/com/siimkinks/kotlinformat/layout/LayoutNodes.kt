package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtBackingField
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpressionWithTypeRHS
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtClass
import com.siimkinks.kotlinformat.syntax.KtDeclaration
import com.siimkinks.kotlinformat.syntax.KtDestructuringDeclaration
import com.siimkinks.kotlinformat.syntax.KtNameReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtNamedFunction
import com.siimkinks.kotlinformat.syntax.KtParameter
import com.siimkinks.kotlinformat.syntax.KtPostfixExpression
import com.siimkinks.kotlinformat.syntax.KtProperty
import com.siimkinks.kotlinformat.syntax.KtPropertyAccessor
import com.siimkinks.kotlinformat.syntax.KtQualifiedExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.children
import com.siimkinks.kotlinformat.syntax.firstChild
import com.siimkinks.kotlinformat.syntax.prevLeaf
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.lexer.KtTokens

internal fun SyntaxNode.isTrailingLambdaOfCallWithOneArgument(): Boolean {
  val call = generateSequence(parent, SyntaxNode::parent)
    .first { it is KtCallExpression }
  return (call as KtCallExpression)
    .valueArgumentList
    ?.arguments
    .orEmpty()
    .size <= 1
}

internal fun SyntaxNode.wrappedOperand(): SyntaxNode? {
  if (
    this !is KtBinaryExpressionWithTypeRHS &&
    this !is KtPostfixExpression
  ) {
    return null
  }
  val children = significantChildren()
  val wraps = when (this) {
    is KtBinaryExpressionWithTypeRHS -> children.size == 3 &&
        children[1].text.let { it == "as" || it == "as?" }
    else -> children.size == 2 && children[1].text == "!!"
  }
  return children
    .first()
    .takeIf { wraps }
}

internal fun SyntaxNode.unwrappedBody(): SyntaxNode? = generateSequence(
  wrappedOperand(),
  SyntaxNode::wrappedOperand
)
.lastOrNull()
?.takeIf { it is KtCallExpression || it is KtQualifiedExpression }

internal fun SyntaxNode.leftmostOperand(): SyntaxNode = when (this) {
  is KtBinaryExpression -> significantChildren()
    .first()
    .leftmostOperand()
  else -> this
}

internal fun SyntaxNode.startsInitializer(): Boolean = when (val parent = parent) {
  is KtBinaryExpression -> parent
        .significantChildren()
        .first() == this &&
      parent.startsInitializer()
  else -> followsEquals()
}

internal fun List<SyntaxNode>.operatorIndex(): Int {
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

internal fun SyntaxNode.childList(): List<SyntaxNode> = children().toList()

internal val SyntaxNode.isWhitespace get() = elementType == TokenType.WHITE_SPACE

internal val enumEntryTerminators = setOf(KtTokens.COMMA, KtTokens.SEMICOLON)

private val fullFormEntryTokens = setOf(KtTokens.VAL_KEYWORD, KtTokens.VAR_KEYWORD, KtTokens.EQ)

internal val KtDestructuringDeclaration.isParenthesizedNames get() =
    findChildByType(KtTokens.LPAR) != null &&
    entries.none { entry ->
      entry
        .childList()
        .any { it.elementType in fullFormEntryTokens }
    }

internal fun SyntaxNode.endsEmptyEnumEntries(): Boolean {
  if (
    elementType != KtTokens.SEMICOLON ||
    (parent?.parent as? KtClass)?.isEnum != true
  ) {
    return false
  }
  var previous = prevSibling
  while (previous != null) {
    if (previous is KtDeclaration) return false
    previous = previous.prevSibling
  }
  return true
}

internal fun List<SyntaxNode>.enumEntryCodeSize() = indexOfLast {
      !it.isWhitespace &&
          !it.isComment &&
          it.textLength > 0
    } +
    1

internal fun SyntaxNode.significantChildren(): List<SyntaxNode> {
  val children = ArrayList<SyntaxNode>()
  var child = firstChild
  while (child != null) {
    if (!child.isWhitespace && child.textLength > 0) {
      children += child
    }
    child = child.nextSibling
  }
  return children
}

internal val SyntaxNode.isComment get() = this is Comment

internal fun SyntaxNode.precedesAccessor() = nextCode()
  .let { it is KtPropertyAccessor || it is KtBackingField }

internal fun SyntaxNode.followsEquals(): Boolean = when (parent) {
  is KtNamedFunction,
  is KtProperty,
  is KtPropertyAccessor,
  is KtBackingField,
  is KtDestructuringDeclaration -> {
    var previous = prevSibling
    while (previous != null && (previous.isWhitespace || previous.isComment)) {
      previous = previous.prevSibling
    }
    previous?.elementType == KtTokens.EQ
  }
  else -> false
}

internal fun SyntaxNode.hasWhitespaceInside(): Boolean {
  var child = firstChild
  while (child != null) {
    if (
      child.isWhitespace ||
      child.isComment ||
      child.hasWhitespaceInside()
    ) {
      return true
    }
    child = child.nextSibling
  }
  return false
}

internal fun SyntaxNode.nextCode(): SyntaxNode? {
  var next = nextSibling
  while (next != null && (next.isWhitespace || next.isComment)) {
    next = next.nextSibling
  }
  return next
}

internal fun SyntaxNode.nextSignificant(): SyntaxNode? {
  var next = nextSibling
  while (next != null && (next.isWhitespace || next.textLength == 0)) {
    next = next.nextSibling
  }
  return next
}

internal fun SyntaxNode.previousSignificant(): SyntaxNode? {
  var previous = prevSibling
  while (
    previous != null &&
    (previous.isWhitespace || previous.textLength == 0)
  ) {
    previous = previous.prevSibling
  }
  return previous
}

internal val SyntaxNode.hasLineBreakBefore get() = prevSibling?.let { it.isWhitespace && '\n' in it.text } == true

internal val SyntaxNode.startsLine: Boolean
  get() {
    var leaf = prevLeaf()
    while (leaf != null && leaf.textLength == 0) {
      leaf = leaf.prevLeaf()
    }
    return leaf == null || (leaf is WhiteSpace && '\n' in leaf.text)
  }

internal fun String.indentLength() = takeWhile { it == ' ' || it == '\t' }.length

internal fun SyntaxNode.isLongLambdaCall(): Boolean {
  val call = this as? KtCallExpression ?: return false
  val name = (call.calleeExpression as? KtNameReferenceExpression)?.referencedName ?: return false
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

internal val SyntaxNode.hasLineBreakAfter get() = nextSibling?.let { it.isWhitespace && '\n' in it.text } == true

/** A `/* … */` comment with code on both sides on the same line. */
internal val SyntaxNode.isInlineComment get() =
    elementType == KtTokens.BLOCK_COMMENT &&
    '\n' !in text &&
    !hasLineBreakBefore &&
    !hasLineBreakAfter

internal fun SyntaxNode.trailingComments(): List<SyntaxNode> = when (this) {
  is KtParameter -> childList()
    .takeLastWhile { it.isWhitespace || it.isComment }
    .filter(SyntaxNode::isComment)
  else -> emptyList()
}

internal val SyntaxNode.leadsItem get() =
    elementType == KtTokens.BLOCK_COMMENT &&
    '\n' !in text &&
    !hasLineBreakAfter

internal val SyntaxNode.endsWithLineComment: Boolean
  get() {
    var last = this
    while (true) {
      last = last.lastChild ?: return last.elementType == KtTokens.EOL_COMMENT
    }
  }

internal val logicalOperators = setOf(KtTokens.ANDAND, KtTokens.OROR)
