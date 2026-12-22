package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.parse.isInfixChain
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpressionWithTypeRHS
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtBlockStringTemplateEntry
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtClassBody
import com.siimkinks.kotlinformat.syntax.KtClassOrObject
import com.siimkinks.kotlinformat.syntax.KtCollectionLiteralExpression
import com.siimkinks.kotlinformat.syntax.KtConstantExpression
import com.siimkinks.kotlinformat.syntax.KtDotQualifiedExpression
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFunctionLiteral
import com.siimkinks.kotlinformat.syntax.KtLambdaExpression
import com.siimkinks.kotlinformat.syntax.KtLiteralStringTemplateEntry
import com.siimkinks.kotlinformat.syntax.KtNameReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtObjectLiteralExpression
import com.siimkinks.kotlinformat.syntax.KtParameterList
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.KtPostfixExpression
import com.siimkinks.kotlinformat.syntax.KtQualifiedExpression
import com.siimkinks.kotlinformat.syntax.KtStringTemplateExpression
import com.siimkinks.kotlinformat.syntax.KtThisExpression
import com.siimkinks.kotlinformat.syntax.KtTryExpression
import com.siimkinks.kotlinformat.syntax.KtTypeReference
import com.siimkinks.kotlinformat.syntax.KtValueArgument
import com.siimkinks.kotlinformat.syntax.KtValueArgumentList
import com.siimkinks.kotlinformat.syntax.KtWhenEntry
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.children
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.lexer.KtTokens

/**
 * `a ?: b ?: c`, breaking before every `?:` when it doesn't fit or the first operand spans lines, and always when the
 * first operand is a call or a chain with a call and the whole expression is wider than [VERY_SHORT]. A single `?:`
 * after a call with no receiver, other than as a call argument, breaks instead when its line holds more than
 * [SHORT_SIGNATURE] columns after its indentation. A single `?:` that fills its parentheses breaks only when it doesn't
 * fit. A first operand that is a chain breaks with it. A cast around the first operand counts as part of its last line.
 * After a call whose arguments break, every `?:` starts at the column of its `)`, and after a `}` on its own line, at
 * the column of that `}`.
 */
internal fun DocBuilder.elvis(node: SyntaxNode): Doc {
  val operands = ArrayDeque<SyntaxNode>()
  val before = ArrayDeque<List<SyntaxNode>>()
  val after = ArrayDeque<List<SyntaxNode>>()
  var first = node
  while (first.isElvis()) {
    val children = first.significantChildren()
    val operatorIndex = children.operatorIndex()
    if (operatorIndex < 0) throw Unsupported()
    operands.addFirst(children.last())
    before.addFirst(children.subList(1, operatorIndex))
    after.addFirst(
      children.subList(operatorIndex + 1, children.size - 1)
    )
    first = children.first()
  }
  val id = GroupId()
  val subject = first
    .takeIf { it is KtBinaryExpressionWithTypeRHS }
    ?.wrappedOperand()
    ?: first
  val (firstDoc, firstArguments) = when {
    subject != first && subject is KtQualifiedExpression -> supportedOr(
      { verbatim(first) to null }
    ) {
      val children = first.significantChildren()
      concat(
        chain(
          node = subject,
          breakWith = id
        )
        .first,
        text(" ${children[1].text} "),
        typeReference(children[2])
      ) to null
    }
    first is KtQualifiedExpression -> supportedOr({ verbatim(first) to null }) {
      chain(
        node = first,
        breakWith = id
      )
    }
    else -> head(first)
      .let { it.doc to (it.arguments ?: it.brace) }
  }
  val (leading, trailing) = placedComments(before)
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
  val commented = before.any(List<SyntaxNode>::isNotEmpty) ||
      after.any { comments -> !comments.all { it.leadsItem } }
  val flatRest = Doc.Concat(
    rest.map {
      concat(text(" "), it)
    }
  )
  val restWidth = flatRest
    .flatWidth()
    ?: Int.MAX_VALUE
  val fillsParentheses = operands.size == 1 && node.parent is KtParenthesizedExpression
  val afterPlainCall = subject is KtCallExpression &&
      node.parent !is KtValueArgument &&
      !commented &&
      !fillsParentheses &&
      operands.size == 1 &&
      restWidth < SHORT_SIGNATURE
  val wholeWidth = concat(firstDoc, flatRest)
    .flatWidth()
    ?: Int.MAX_VALUE
  val afterCall = !afterPlainCall &&
      !fillsParentheses &&
      subject.makesCall() &&
      wholeWidth > VERY_SHORT
  val shortLineMeasure = when {
    afterPlainCall -> Doc.IfGroupBreaks(
      id = id,
      breakDoc = emptyDoc,
      flatDoc = emptyDoc,
      undecidedDoc = Doc.IfShortLine(
        maxWidth = SHORT_SIGNATURE - restWidth,
        shortDoc = emptyDoc,
        longDoc = concat(Doc.IfBreak(Doc.HardLine), tooWide),
        measureExactly = true
      )
    )
    else -> emptyDoc
  }
  return Doc.Group(
    doc = concat(
      Doc.Concat(listOf(firstDoc) + trailing[0]),
      alignedAfter(
        arguments = firstArguments,
        aligned = rest,
        otherwise = concat(
          shortLineMeasure,
          indent(
            config.indent,
            Doc.Concat(
              rest.map {
                concat(line, it)
              }
            )
          )
        )
      )
    ),
    forceBreak = commented ||
        operands.size + first.parenthesizedElvisCount() >= 2 ||
        afterCall,
    id = id
  )
}

/**
 * What goes between an operator and its right operand: [separator] when there are no comments or only `/* … */` ones
 * followed by the operand on their line, which stay attached to the operand. Otherwise the comments in order,
 * end-of-line ones on the operator's line and own-line ones on their own lines, then a line break.
 */
private fun DocBuilder.commentsBefore(
  comments: List<SyntaxNode>,
  separator: Doc
): Doc {
  if (comments.all { it.leadsItem }) {
    return Doc.Concat(
      listOf(separator) +
          comments.map {
            concat(comment(it), text(" "))
          }
    )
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

internal fun SyntaxNode.isElvis() = (this as? KtBinaryExpression)?.operationToken == KtTokens.ELVIS

internal fun SyntaxNode.isAssignment() = (this as? KtBinaryExpression)?.operationToken in KtTokens.ALL_ASSIGNMENTS

internal fun SyntaxNode.precedence(): Int? = when ((this as? KtBinaryExpression)?.operationToken) {
  KtTokens.MUL,
  KtTokens.DIV,
  KtTokens.PERC -> 1
  KtTokens.PLUS,
  KtTokens.MINUS -> ADDITIVE
  KtTokens.RANGE,
  KtTokens.RANGE_UNTIL -> RANGE
  KtTokens.IDENTIFIER -> INFIX
  KtTokens.IN_KEYWORD,
  KtTokens.NOT_IN -> 5
  KtTokens.LT,
  KtTokens.GT,
  KtTokens.LTEQ,
  KtTokens.GTEQ -> 6
  KtTokens.EQEQ,
  KtTokens.EXCLEQ,
  KtTokens.EQEQEQ,
  KtTokens.EXCLEQEQEQ -> 7
  else -> null
}

internal fun DocBuilder.assignment(node: SyntaxNode): Doc {
  val children = node.significantChildren()
  if (
    children.size != 3 ||
    children[1].elementType != KtNodeTypes.OPERATION_REFERENCE
  ) {
    throw Unsupported()
  }
  if (children[0] !is KtExpression || children[2] !is KtExpression) {
    throw Unsupported()
  }
  return concat(
    element(children[0]),
    text(" ${children[1].text}"),
    initializer(children[2])
  )
}

internal fun DocBuilder.operation(node: SyntaxNode): Doc {
  val level = node
    .precedence()
    ?: throw Unsupported()
  if (
    (node as KtExpression).isInfixChain() &&
    !node.rejectsParentheses()
  ) {
    infixChain(node)?.let {
      return it
    }
  }
  val operands = mutableListOf<SyntaxNode>()
  val operators = mutableListOf<String>()
  val operatorComments = mutableListOf<List<SyntaxNode>>()
  val commentsBeforeOperator = mutableListOf<List<SyntaxNode>>()
  val binaries = ArrayDeque<List<SyntaxNode>>()
  var leftmost = node
  while (leftmost.precedence() == level) {
    val children = leftmost.significantChildren()
    val operator = children.operatorIndex()
    if (operator < 0 || (operator > 1 && level != RANGE)) {
      throw Unsupported()
    }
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
      level <= ADDITIVE &&
          (it as? KtQualifiedExpression)?.chainRoot() is KtCallExpression -> supportedOr({ verbatim(it) }) {
            chain(
              node = it,
              breakWith = operationId
            )
            .first
          }
      else -> element(it)
    }
  }
  if (level == RANGE) {
    if (
      (operatorComments + commentsBeforeOperator)
        .flatten()
        .any { !it.isInlineComment }
    ) {
      throw Unsupported()
    }
    return Doc.Concat(
      listOf(docs.first()) +
          operators.flatMapIndexed { index, operator ->
            listOf(
              Doc.Concat(
                commentsBeforeOperator[index].map {
                  concat(text(" "), comment(it))
                }
              ),
              text(
                when {
                  config.spaceAroundRanges -> " $operator "
                  else -> operator
                }
              ),
              Doc.Concat(
                operatorComments[index].map {
                  concat(comment(it), text(" "))
                }
              ),
              docs[index + 1]
            )
          }
    )
  }
  val attached = operators.all { it == "to" } ||
      (
        level > ADDITIVE &&
        (docs.any(Doc::containsHardBreak) || operands.any(shortScriptChains::contains))
      )
  val decider = GroupId()
  val separator = when {
    attached -> Doc.IfGroupBreaks(
      id = decider,
      breakDoc = indent(config.continuationIndent, Doc.HardLine),
      flatDoc = text(" ")
    )
    else -> line
  }
  val firstRoot = (operands.first() as? KtQualifiedExpression)
    ?.chainRoot()
    ?: operands.first()
  val parenthesizedFirst = !attached &&
      firstRoot is KtParenthesizedExpression &&
      !firstRoot.significantChildren()[1].isLogical()
  val trailingValue = level <= ADDITIVE &&
      operands.size == 2 &&
      firstRoot !is KtParenthesizedExpression &&
      (operatorComments + commentsBeforeOperator)
        .flatten()
        .isEmpty() &&
      operands[1].isPlainValue() &&
      docs
        .first()
        .containsHardBreak() &&
      !docs[1].containsHardBreak()
  if (trailingValue) {
    return concat(
      docs.first(),
      text(" ${operators.first()}"),
      Doc.IfFits(
        measure = concat(text(" "), docs[1]),
        flatDoc = text(" "),
        breakDoc = indent(config.continuationIndent, Doc.HardLine)
      ),
      docs[1]
    )
  }
  val chainFirst = level > INFIX &&
      operands.size == 2 &&
      !attached &&
      operands.first() is KtQualifiedExpression &&
      (operatorComments + commentsBeforeOperator)
        .flatten()
        .isEmpty() &&
      operands[1].isPlainValue()
  val joinsWideText = level == ADDITIVE &&
      !inTemplate &&
      operators.all { it == "+" } &&
      operands.count(SyntaxNode::isTextWithSpaces) > 1 &&
      docs.sumOf { it.flatWidth() ?: 0 } + operators.size * " + ".length > SHORT_SIGNATURE
  val wideTextMeasure = when {
    joinsWideText -> Doc.IfGroupBreaks(
      id = operationId,
      breakDoc = emptyDoc,
      flatDoc = emptyDoc,
      undecidedDoc = concat(Doc.IfBreak(Doc.HardLine), tooWide)
    )
    else -> emptyDoc
  }
  val firstMark = MarkId()
  val tail = Doc.Concat(
    operators.mapIndexed { index, operator ->
      concat(
        text(" $operator"),
        commentsBefore(
          comments = operatorComments[index],
          separator = when {
            parenthesizedFirst && index == 0 -> Doc.IfBrokenSince(
              id = firstMark,
              breakDoc = Doc.IfFits(
                measure = concat(text(" "), docs[1]),
                flatDoc = text(" "),
                breakDoc = separator
              ),
              flatDoc = separator
            )
            else -> separator
          }
        ),
        docs[index + 1]
      )
    }
  )
  val whole = when {
    attached -> concat(
      Doc.Group(
        doc = text(""),
        id = decider
      ),
      docs.first(),
      tail
    )
    parenthesizedFirst -> Doc.Group(
      doc = concat(
        Doc.Mark(firstMark),
        Doc.AtLineIndent(docs.first()),
        wideTextMeasure,
        indent(config.continuationIndent, tail)
      ),
      id = operationId
    )
    else -> Doc.Group(
      doc = indent(
        config.continuationIndent,
        docs.first(),
        wideTextMeasure,
        tail
      ),
      id = operationId
    )
  }
  if (!chainFirst) return whole
  val chainBreaks = GroupId()
  val first = supportedOr({ verbatim(operands.first()) }) {
    chain(
      node = operands.first(),
      breakWith = chainBreaks
    )
    .first
  }
  return Doc.IfFits(
    measure = concat(
      docs.first(),
      text(" ${operators.first()} "),
      docs[1]
    )
    .flat(),
    flatDoc = whole,
    breakDoc = concat(
      Doc.Group(
        doc = text(""),
        forceBreak = true,
        id = chainBreaks
      ),
      first,
      text(" ${operators.first()}"),
      Doc.IfFits(
        measure = concat(text(" "), docs[1]),
        flatDoc = text(" "),
        breakDoc = indent(config.continuationIndent, Doc.HardLine)
      ),
      docs[1]
    )
  )
}

private class InfixLinks(
  val doc: Doc,
  val alwaysBreaks: Boolean
)

/**
 * `SELECT FROM BOOK LIMIT 10` on one line when it fits and is at most [SHORT_SIGNATURE] wide, otherwise with a line per
 * infix call, each starting with the function's name. Kotlin only continues an expression on a line that starts with a
 * name inside brackets, so anywhere else a chain that breaks gets parentheses. Null when an operand ends with a block,
 * whose `}` the next call follows instead.
 */
private fun DocBuilder.infixChain(node: SyntaxNode): Doc? {
  val links = infixLinks(node) ?: return null
  if (node.isInsideBrackets()) {
    return Doc.Group(
      doc = links.doc,
      forceBreak = links.alwaysBreaks
    )
  }
  val id = GroupId()
  addBraceGroup(id)
  return Doc.Group(
    doc = concat(
      Doc.IfBreak(text("(")),
      indent(config.indent, softLine, links.doc),
      softLine,
      Doc.IfBreak(text(")"))
    ),
    forceBreak = links.alwaysBreaks,
    id = id
  )
}

private fun DocBuilder.infixLinks(
  node: SyntaxNode
): InfixLinks? {
  val calls = ArrayDeque<List<SyntaxNode>>()
  var first = node
  while (first.precedence() == INFIX) {
    val children = first.significantChildren()
    if (children.operatorIndex() < 0) throw Unsupported()
    calls.addFirst(children)
    first = children.first()
  }
  val before = calls.map { it.subList(1, it.operatorIndex()) }
  val after = calls.map { it.subList(it.operatorIndex() + 1, it.size - 1) }
  val (leading, trailing) = placedComments(before)
  val operands = listOf(first) + calls.map(List<SyntaxNode>::last)
  val docs = operands.map(::element)
  val joinsBlocks = operands.indices.any {
    operands[it].endsWithLambda() &&
        docs[it].containsHardBreak()
  }
  if (joinsBlocks) return null
  val receiver = Doc.Concat(listOf(docs.first()) + trailing.first())
  val links = calls.mapIndexed { index, children ->
    Doc.Concat(
      leading[index] +
          text(children[children.operatorIndex()].text) +
          commentsBefore(
            comments = after[index],
            separator = text(" ")
          ) +
          docs[index + 1] +
          trailing[index + 1]
    )
  }
  val doc = indent(
    config.continuationIndent,
    receiver,
    Doc.Concat(
      links.map {
        concat(line, it)
      }
    )
  )
  return InfixLinks(
    doc = doc,
    alwaysBreaks = (doc.flatWidth() ?: Int.MAX_VALUE) > SHORT_SIGNATURE ||
        before
          .flatten()
          .any { !it.isInlineComment }
  )
}

private fun SyntaxNode.endsWithLambda(): Boolean = when (this) {
  is KtLambdaExpression -> true
  is KtCallExpression -> lambdaArguments.isNotEmpty()
  else -> false
}

private fun SyntaxNode.isInsideBrackets(): Boolean = generateSequence(
  parent,
  SyntaxNode::parent
)
.firstNotNullOfOrNull { parent ->
  when (parent) {
    is KtParenthesizedExpression,
    is KtValueArgumentList,
    is KtParameterList,
    is KtCollectionLiteralExpression,
    is KtWhenExpression -> true
    is KtBlockExpression,
    is KtClassBody,
    is KtFunctionLiteral,
    is KtWhenEntry,
    is KtBlockStringTemplateEntry -> false
    else -> true.takeIf { parent.elementType in bracketedContainers }
  }
}
?: false

/** Whether `(` before this expression would join the annotation or the class header before it. */
private fun SyntaxNode.rejectsParentheses(): Boolean {
  val start = generateSequence(this, SyntaxNode::parent)
    .takeWhile { it.startOffset == startOffset && it !is KtBlockExpression }
    .toList()
  val previous = start
    .last()
    .previousSignificant()
  return !isInsideBrackets() &&
      (
        start.any { it.parent is KtAnnotatedExpression } ||
        (previous is KtClassOrObject && previous.body == null)
      )
}

private val bracketedContainers = setOf(
  KtNodeTypes.INDICES,
  KtNodeTypes.CONDITION,
  KtNodeTypes.LOOP_RANGE
)

private fun SyntaxNode.isTextWithSpaces() = (this as? KtStringTemplateExpression)
  ?.entries
  .orEmpty()
  .any { it is KtLiteralStringTemplateEntry && ' ' in it.text }

private fun SyntaxNode.isPlainValue(): Boolean = when (this) {
  is KtConstantExpression,
  is KtNameReferenceExpression,
  is KtThisExpression,
  is KtStringTemplateExpression -> true
  is KtDotQualifiedExpression -> receiverExpression.isPlainValue() &&
      selectorExpression is KtNameReferenceExpression
  else -> false
}

private fun SyntaxNode.makesCall(): Boolean = when (this) {
  is KtQualifiedExpression -> selectorExpression is KtCallExpression ||
      receiverExpression.makesCall()
  is KtCallExpression -> true
  is KtPostfixExpression -> baseExpression?.makesCall() == true
  else -> false
}

private fun SyntaxNode.parenthesizedElvisCount(): Int {
  val root = (this as? KtQualifiedExpression)
    ?.chainRoot()
    ?: this
  val inner = (root as? KtParenthesizedExpression)?.expression ?: return 0
  return generateSequence<SyntaxNode>(inner) {
    it.takeIf(SyntaxNode::isElvis)
      ?.significantChildren()
      ?.first()
  }
  .count(SyntaxNode::isElvis)
}

private fun KtExpression.chainRoot(): KtExpression = when (this) {
  is KtQualifiedExpression -> receiverExpression.chainRoot()
  else -> this
}

internal fun SyntaxNode.isLogical() = (this as? KtBinaryExpression)?.operationToken in logicalOperators

/**
 * `a && b || c` on one line when it fits, otherwise breaking after every `&&` and `||`, all at one indent. With
 * [breakWith], it also breaks when that group breaks. Operands wider than [SHORT_SIGNATURE] always break, inside
 * parentheses ([parenthesized]) only when there are three or more, and parentheses among them then break only by this
 * rule or when they don't fit. Otherwise operands in parentheses break whenever the chain breaks. A first operand that
 * spans lines is indented one extra level, so its `)` or links sit deeper than the operands that follow. [nested] lays
 * out the inside of parentheses or a condition: operands share the enclosing indent and break with the enclosing group.
 * With [afterEquals] the result starts with the space after `=`, or with a line break when the operands always break
 * and the line would hold more than [SHORT_SIGNATURE] columns through the first operator, unless the parameters of
 * [breaksWith] have broken.
 */
internal fun DocBuilder.logical(
  node: SyntaxNode,
  breakWith: GroupId? = null,
  nested: Boolean = false,
  breaksWith: GroupId? = null,
  operandsBreakOnTheirOwn: Boolean = false,
  afterEquals: Boolean = false,
  parenthesized: Boolean = false
): Doc {
  val operands = mutableListOf<SyntaxNode>()
  val operators = mutableListOf<String>()
  val operatorComments = mutableListOf<List<SyntaxNode>>()
  val pending = ArrayDeque<List<SyntaxNode>>()
  var next: SyntaxNode? = node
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
  val id = GroupId()
  val built = operands.map { operand ->
    when {
      operand.isParenthesizedLogical() -> parenthesizedLogical(
        node = operand,
        breakWith = when {
          operandsBreakOnTheirOwn -> null
          nested -> breakWith
          else -> id
        }
      )
      .first
      else -> element(operand)
    }
  }
  val width = Doc
    .Concat(built)
    .flatWidth()
    ?.let { it + operators.sumOf { operator -> operator.length + 2 } }
    ?: Int.MAX_VALUE
  val wide = (!parenthesized || node.logicalOperandCount() > 2) &&
      width > SHORT_SIGNATURE
  val docs = when {
    wide -> built.mapIndexed { index, doc ->
      when {
        operands[index].isParenthesizedLogical() -> (doc as Doc.Group).copy(breakWith = emptyList())
        else -> doc
      }
    }
    else -> built
  }
  val separator = when {
    wide -> Doc.HardLine
    breakWith == null -> line
    else -> Doc.IfGroupBreaks(
      id = breakWith,
      breakDoc = Doc.HardLine,
      flatDoc = line
    )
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
  val firstLineWidth = when {
    afterEquals &&
        wide &&
        !first.containsHardBreak() -> first
          .flatWidth()
          ?.let { " ".length + it + " ${operators.first()}".length }
    else -> null
  }
  return Doc.Group(
    doc = indent(
      config.continuationIndent,
      when {
        firstLineWidth != null -> afterBrokenParameters(
          parameters = breaksWith,
          otherwise = Doc.IfShortLine(
            maxWidth = SHORT_SIGNATURE - firstLineWidth,
            shortDoc = text(" "),
            longDoc = Doc.HardLine,
            measureExactly = true
          )
        )
        afterEquals -> text(" ")
        else -> emptyDoc
      },
      first,
      tail(separator)
    ),
    id = id,
    breakWith = listOfNotNull(breaksWith)
  )
}

private fun afterBrokenParameters(
  parameters: GroupId?,
  otherwise: Doc
): Doc = when (parameters) {
  null -> otherwise
  else -> Doc.IfGroupBreaks(
    id = parameters,
    breakDoc = text(" "),
    flatDoc = otherwise
  )
}

internal fun SyntaxNode.isParenthesizedInfixChain(): Boolean = (this as? KtParenthesizedExpression)
  ?.expression
  .isInfixChain()

internal fun SyntaxNode.isParenthesizedLogical(): Boolean {
  if (this !is KtParenthesizedExpression) return false
  val children = significantChildren()
  return children.size == 3 && children[1].isLogical()
}

/**
 * `(a && b)` on one line when it fits, otherwise with every operand on its own line inside the parentheses. With
 * [breakWith], it also breaks when that group breaks. Also returns the id of the parentheses' group.
 */
internal fun DocBuilder.parenthesizedLogical(
  node: SyntaxNode,
  breakWith: GroupId? = null
): Pair<Doc, GroupId> {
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
          nested = true,
          parenthesized = true
        )
      ),
      softLine,
      text(")")
    ),
    id = id,
    breakWith = listOfNotNull(breakWith)
  ) to id
}

internal fun DocBuilder.parenthesized(
  node: SyntaxNode,
  id: GroupId = GroupId()
): Doc {
  val children = node.significantChildren()
  if (children.size != 3 || children.any(SyntaxNode::isComment)) {
    throw Unsupported()
  }
  if (children[1].isLogical()) {
    return parenthesizedLogical(node).first
  }
  val links = when {
    node.isParenthesizedInfixChain() -> infixLinks(children[1])
    else -> null
  }
  if (links != null) {
    return Doc.Group(
      doc = concat(
        text("("),
        indent(config.indent, softLine, links.doc),
        softLine,
        text(")")
      ),
      forceBreak = links.alwaysBreaks,
      id = id
    )
  }
  val content = children[1]
  if (
    content is KtLambdaExpression ||
    content is KtWhenExpression ||
    content is KtTryExpression ||
    content is KtObjectLiteralExpression
  ) {
    return concat(text("("), element(children[1]), text(")"))
  }
  return Doc.Group(
    doc = concat(
      text("("),
      indent(config.indent, softLine, element(children[1])),
      softLine,
      text(")")
    ),
    id = id
  )
}

internal fun SyntaxNode.assertedOperand(): SyntaxNode? {
  if (this !is KtPostfixExpression) return null
  val children = significantChildren()
  return children
    .first()
    .takeIf {
      children.size == 2 &&
          children[1].text == "!!" &&
          it is KtQualifiedExpression
    }
}

internal fun DocBuilder.prefix(node: SyntaxNode): Doc {
  val children = node.significantChildren()
  if (
    children.size != 2 ||
    children[0].elementType != KtNodeTypes.OPERATION_REFERENCE
  ) {
    throw Unsupported()
  }
  val operator = children[0].text
  val operand = children[1]
  if (operand !is KtExpression) throw Unsupported()
  val separator = when {
    operand.text.first() in "+-" &&
        operator.last() == operand.text.first() -> " "
    else -> ""
  }
  return concat(text(operator + separator), element(operand))
}

internal fun DocBuilder.postfix(node: SyntaxNode): Doc {
  val children = node.significantChildren()
  if (
    children.size != 2 ||
    children[1].elementType != KtNodeTypes.OPERATION_REFERENCE
  ) {
    throw Unsupported()
  }
  if (children[0] !is KtExpression) throw Unsupported()
  return concat(element(children[0]), text(children[1].text))
}

internal fun DocBuilder.typeCheck(node: SyntaxNode): Doc {
  val children = node.significantChildren()
  if (
    children.size != 3 ||
    children[1].elementType != KtNodeTypes.OPERATION_REFERENCE
  ) {
    throw Unsupported()
  }
  if (children[0] !is KtExpression || children[2] !is KtTypeReference) {
    throw Unsupported()
  }
  return concat(
    element(children[0]),
    text(" ${children[1].text} "),
    typeReference(children[2])
  )
}
