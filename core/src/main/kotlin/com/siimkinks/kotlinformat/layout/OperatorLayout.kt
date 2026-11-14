package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.parse.comments
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtTypeReference

/**
 * `a ?: b ?: c`, breaking before every `?:` when it doesn't fit or the first operand spans lines. A first operand
 * that is a chain breaks with it. After a call whose arguments break, every `?:` starts at the column of its `)`, and
 * after a `}` on its own line, at the column of that `}`.
 */
internal fun DocBuilder.elvis(node: ASTNode): Doc {
  val operands = mutableListOf<ASTNode>()
  val before = mutableListOf<List<ASTNode>>()
  val after = mutableListOf<List<ASTNode>>()
  var first = node
  while (first.isElvis()) {
    val children = first.significantChildren()
    val operatorIndex = children.indexOfFirst { it.elementType == KtNodeTypes.OPERATION_REFERENCE }
    val supported = operatorIndex >= 1 && !children.first().isComment && !children.last().isComment &&
      children.subList(1, children.size - 1).all { it.isComment || it == children[operatorIndex] }
    if (!supported) throw Unsupported()
    operands.add(0, children.last())
    before.add(0, children.subList(1, operatorIndex))
    after.add(0, children.subList(operatorIndex + 1, children.size - 1))
    first = children.first()
  }
  val id = GroupId()
  val (firstDoc, firstArguments) = when (first.psi) {
    is KtQualifiedExpression -> supportedOr({ verbatim(first) to null }) {
      chain(
        node = first,
        breakWith = id
      )
    }
    else -> head(first).let { it.doc to (it.arguments ?: it.brace) }
  }
  val leading = operands.map { mutableListOf<Doc>() }
  val trailing = (0..operands.size).map { mutableListOf<Doc>() }
  before.forEachIndexed { index, comments ->
    var ownLine = false
    comments.forEach { comment ->
      if (comment.hasLineBreakBefore) ownLine = true
      when {
        ownLine -> leading[index] += concat(comment(comment), Doc.HardLine)
        else -> trailing[index] += concat(text(" "), comment(comment))
      }
    }
  }
  val rest = operands.mapIndexed { index, operand ->
    val operator = when {
      after[index].isEmpty() -> text("?: ")
      else -> concat(
        text("?:"),
        commentsBefore(
          comments = after[index],
          separator = text(" ")
        )
      )
    }
    Doc.Concat(leading[index] + operator + element(operand) + trailing[index + 1])
  }
  val commented = before.any(List<ASTNode>::isNotEmpty) ||
    after.any { comments -> !comments.all { it.isInlineComment } }
  return Doc.Group(
    doc = concat(
      Doc.Concat(listOf(firstDoc) + trailing[0]),
      alignedAfter(
        arguments = firstArguments,
        aligned = rest,
        otherwise = indent(
          config.indent,
          Doc.Concat(rest.map { concat(line, it) })
        )
      )
    ),
    forceBreak = commented,
    id = id
  )
}

/**
 * What goes between an operator and its right operand: [separator] when there are no comments or only inline ones,
 * which stay attached to the operand. Otherwise the comments in order, end-of-line ones on the operator's line and
 * own-line ones on their own lines, then a line break.
 */
private fun DocBuilder.commentsBefore(comments: List<ASTNode>, separator: Doc): Doc {
  if (comments.all { it.isInlineComment }) {
    return Doc.Concat(listOf(separator) + comments.map { concat(comment(it), text(" ")) })
  }
  val parts = mutableListOf<Doc>()
  var ownLine = false
  comments.forEach { comment ->
    if (comment.hasLineBreakBefore) ownLine = true
    parts += when {
      ownLine -> concat(Doc.HardLine, comment(comment))
      else -> concat(text(" "), comment(comment))
    }
  }
  parts += Doc.HardLine
  return Doc.Concat(parts)
}

internal fun ASTNode.isElvis() = (psi as? KtBinaryExpression)?.operationToken == KtTokens.ELVIS

internal fun ASTNode.isAssignment() = (psi as? KtBinaryExpression)?.operationToken in KtTokens.ALL_ASSIGNMENTS

internal fun ASTNode.precedence(): Int? = when ((psi as? KtBinaryExpression)?.operationToken) {
  KtTokens.MUL, KtTokens.DIV, KtTokens.PERC -> 1
  KtTokens.PLUS, KtTokens.MINUS -> ADDITIVE
  KtTokens.RANGE, KtTokens.RANGE_UNTIL -> RANGE
  KtTokens.IDENTIFIER -> 4
  KtTokens.IN_KEYWORD, KtTokens.NOT_IN -> 5
  KtTokens.LT, KtTokens.GT, KtTokens.LTEQ, KtTokens.GTEQ -> 6
  KtTokens.EQEQ, KtTokens.EXCLEQ, KtTokens.EQEQEQ, KtTokens.EXCLEQEQEQ -> 7
  else -> null
}

internal fun DocBuilder.assignment(node: ASTNode): Doc {
  val children = node.significantChildren()
  if (children.size != 3 || children[1].elementType != KtNodeTypes.OPERATION_REFERENCE) throw Unsupported()
  if (children[0].psi !is KtExpression || children[2].psi !is KtExpression) throw Unsupported()
  return concat(
    element(children[0]),
    text(" ${children[1].text}"),
    initializer(children[2])
  )
}

internal fun DocBuilder.operation(node: ASTNode): Doc {
  val level = node.precedence() ?: throw Unsupported()
  val operands = mutableListOf<ASTNode>()
  val operators = mutableListOf<String>()
  val operatorComments = mutableListOf<List<ASTNode>>()
  val commentsBeforeOperator = mutableListOf<List<ASTNode>>()
  val binaries = ArrayDeque<List<ASTNode>>()
  var leftmost = node
  while (leftmost.precedence() == level) {
    val children = leftmost.significantChildren()
    val operator = children.operatorIndex()
    if (operator < 0 || operator > 1 && level != RANGE) throw Unsupported()
    binaries.addFirst(children)
    leftmost = children.first()
  }
  operands += leftmost
  for (children in binaries) {
    val operator = children.operatorIndex()
    operators += children[operator].text
    commentsBeforeOperator += listOf(children.subList(1, operator))
    operatorComments += children.subList(operator + 1, children.size - 1)
    operands += children.last()
  }
  val operationId = GroupId()
  val docs = operands.map {
    when {
      level <= ADDITIVE && (it.psi as? KtQualifiedExpression)?.chainRoot() is KtCallExpression -> supportedOr({ verbatim(it) }) {
        chain(
          node = it,
          breakWith = operationId
        ).first
      }
      else -> element(it)
    }
  }
  if (level == RANGE) {
    if ((operatorComments + commentsBeforeOperator).flatten().any { !it.isInlineComment }) throw Unsupported()
    return Doc.Concat(
      listOf(docs.first()) + operators.flatMapIndexed { index, operator ->
        listOf(
          Doc.Concat(commentsBeforeOperator[index].map { concat(text(" "), comment(it)) }),
          text(
            when {
              config.spaceAroundRanges -> " $operator "
              else -> operator
            }
          ),
          Doc.Concat(operatorComments[index].map { concat(comment(it), text(" ")) }),
          docs[index + 1]
        )
      }
    )
  }
  val attached = operators.all { it == "to" } ||
    level > ADDITIVE && (docs.any(Doc::containsHardBreak) || operands.any(shortScriptChains::contains))
  val decider = GroupId()
  val separator = when {
    attached -> Doc.IfGroupBreaks(
      id = decider,
      breakDoc = indent(
        config.continuationIndent,
        Doc.HardLine
      ),
      flatDoc = text(" ")
    )
    else -> line
  }
  val tail = Doc.Concat(
    operators.mapIndexed { index, operator ->
      concat(
        text(" $operator"),
        commentsBefore(
          comments = operatorComments[index],
          separator = separator
        ),
        docs[index + 1]
      )
    }
  )
  return when {
    attached -> concat(
      Doc.Group(
        doc = text(""),
        id = decider
      ),
      docs.first(),
      tail
    )
    else -> Doc.Group(
      doc = indent(
        config.continuationIndent,
        docs.first(),
        tail
      ),
      id = operationId
    )
  }
}

private fun KtExpression.chainRoot(): KtExpression = when (this) {
  is KtQualifiedExpression -> receiverExpression.chainRoot()
  else -> this
}

internal fun ASTNode.isLogical() = (psi as? KtBinaryExpression)?.operationToken in logicalOperators

/**
 * `a && b || c` on one line when it fits, otherwise breaking after every `&&` and `||`, all at one indent. With
 * [breakWith], it also breaks when that group breaks. Operands in parentheses break whenever the chain breaks. A
 * first operand that spans lines is indented one extra level, so its `)` or links sit deeper than the operands that
 * follow. [nested] lays out the inside of such parentheses: operands share the enclosing indent and break with the
 * enclosing group.
 */
internal fun DocBuilder.logical(
  node: ASTNode,
  breakWith: GroupId? = null,
  nested: Boolean = false,
  breaksWith: GroupId? = null,
  operandsBreakOnTheirOwn: Boolean = false
): Doc {
  val operands = mutableListOf<ASTNode>()
  val operators = mutableListOf<String>()
  val operatorComments = mutableListOf<List<ASTNode>>()
  val pending = ArrayDeque<List<ASTNode>>()
  var next: ASTNode? = node
  while (next != null || pending.isNotEmpty()) {
    when {
      next == null -> {
        val children = pending.removeLast()
        val operator = children.operatorIndex()
        operators += children[operator].text
        operatorComments += children.subList(1, children.size - 1) - children[operator]
        next = children.last()
      }
      next.isLogical() -> {
        val children = next.significantChildren()
        if (children.operatorIndex() < 0) throw Unsupported()
        pending.addLast(children)
        next = children.first()
      }
      else -> {
        operands += next
        next = null
      }
    }
  }
  val separator = when (breakWith) {
    null -> line
    else -> Doc.IfGroupBreaks(
      id = breakWith,
      breakDoc = Doc.HardLine,
      flatDoc = line
    )
  }
  val id = GroupId()
  val docs = operands.mapIndexed { index, operand ->
    when {
      operand.isParenthesizedLogical() -> parenthesizedLogical(
        node = operand,
        breakWith = when {
          operandsBreakOnTheirOwn -> null
          nested -> breakWith
          else -> id
        }
      ).first
      else -> element(operand)
    }
  }
  val first = docs.first()
  val rest = docs.drop(1)
  fun tail(separator: Doc) = Doc.Concat(
    operators.mapIndexed { index, operator ->
      concat(
        text(" $operator"),
        commentsBefore(
          comments = operatorComments[index],
          separator = separator
        ),
        rest[index]
      )
    }
  )
  if (nested) return concat(first, tail(separator))
  return Doc.Group(
    doc = indent(
      config.continuationIndent,
      first,
      tail(separator)
    ),
    id = id,
    breakWith = listOfNotNull(breaksWith)
  )
}

internal fun ASTNode.isParenthesizedLogical(): Boolean {
  val children = significantChildren()
  return psi is KtParenthesizedExpression && children.size == 3 && children[1].isLogical()
}

/**
 * `(a && b)` on one line when it fits, otherwise with every operand on its own line inside the parentheses. With
 * [breakWith], it also breaks when that group breaks. Also returns the id of the parentheses' group.
 */
internal fun DocBuilder.parenthesizedLogical(node: ASTNode, breakWith: GroupId? = null): Pair<Doc, GroupId> {
  val id = GroupId()
  return Doc.Group(
    doc = concat(
      text("("),
      indent(
        config.indent,
        softLine,
        logical(
          node = node.significantChildren()[1],
          breakWith = id,
          nested = true
        )
      ),
      softLine,
      text(")")
    ),
    id = id,
    breakWith = listOfNotNull(breakWith)
  ) to id
}

internal fun DocBuilder.parenthesized(node: ASTNode): Doc {
  val children = node.significantChildren()
  if (children.size != 3 || children.any(ASTNode::isComment)) throw Unsupported()
  if (children[1].isLogical()) return parenthesizedLogical(node).first
  return concat(
    text("("),
    element(children[1]),
    text(")")
  )
}

internal fun ASTNode.assertedOperand(): ASTNode? {
  if (psi !is KtPostfixExpression) return null
  val children = significantChildren()
  return children
    .first()
    .takeIf { children.size == 2 && children[1].text == "!!" && it.psi is KtQualifiedExpression }
}

internal fun DocBuilder.prefix(node: ASTNode): Doc {
  val children = node.significantChildren()
  if (children.size != 2 || children[0].elementType != KtNodeTypes.OPERATION_REFERENCE) throw Unsupported()
  val operator = children[0].text
  val operand = children[1]
  if (operand.psi !is KtExpression) throw Unsupported()
  val separator = when {
    operand.text.first() in "+-" && operator.last() == operand.text.first() -> " "
    else -> ""
  }
  return concat(
    text(operator + separator),
    element(operand)
  )
}

internal fun DocBuilder.postfix(node: ASTNode): Doc {
  val children = node.significantChildren()
  if (children.size != 2 || children[1].elementType != KtNodeTypes.OPERATION_REFERENCE) throw Unsupported()
  if (children[0].psi !is KtExpression) throw Unsupported()
  return concat(
    element(children[0]),
    text(children[1].text)
  )
}

internal fun DocBuilder.typeCheck(node: ASTNode): Doc {
  val children = node.significantChildren()
  if (children.size != 3 || children[1].elementType != KtNodeTypes.OPERATION_REFERENCE) throw Unsupported()
  if (children[0].psi !is KtExpression || children[2].psi !is KtTypeReference) throw Unsupported()
  return concat(
    element(children[0]),
    text(" ${children[1].text} "),
    typeReference(children[2])
  )
}
