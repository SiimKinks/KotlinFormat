package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtCatchClause
import com.siimkinks.kotlinformat.syntax.KtDeclaration
import com.siimkinks.kotlinformat.syntax.KtDoWhileExpression
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFinallySection
import com.siimkinks.kotlinformat.syntax.KtForExpression
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtLabelReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtLoopExpression
import com.siimkinks.kotlinformat.syntax.KtTryExpression
import com.siimkinks.kotlinformat.syntax.KtWhenCondition
import com.siimkinks.kotlinformat.syntax.KtWhenConditionInRange
import com.siimkinks.kotlinformat.syntax.KtWhenConditionIsPattern
import com.siimkinks.kotlinformat.syntax.KtWhenConditionWithExpression
import com.siimkinks.kotlinformat.syntax.KtWhenEntry
import com.siimkinks.kotlinformat.syntax.KtWhenEntryGuard
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import com.siimkinks.kotlinformat.syntax.KtWhileExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.children
import com.siimkinks.kotlinformat.syntax.unwrapped
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens

internal fun DocBuilder.ifExpression(
  node: SyntaxNode,
  breakWith: GroupId? = null,
  carried: List<SyntaxNode> = emptyList(),
  endOfChain: List<SyntaxNode> = listOfNotNull(endOfChainComment(node))
): Doc {
  val expression = node as KtIfExpression
  val condition = expression.condition ?: throw Unsupported()
  val then = expression.then ?: throw Unsupported()
  val otherwise = expression.`else`
  val children = node.significantChildren()
  val conditionEnd = children.indexOfFirst { it.elementType == KtTokens.RPAR }
  val thenIndex = children.indexOfFirst { it.elementType == KtNodeTypes.THEN }
  val elseKeyword = children.indexOfFirst { it.elementType == KtTokens.ELSE_KEYWORD }
  val elseIndex = children.indexOfFirst { it.elementType == KtNodeTypes.ELSE }
  if (
    conditionEnd < 0 ||
    thenIndex < 0 ||
    children
      .take(conditionEnd)
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  val afterCondition = children.subList(conditionEnd + 1, thenIndex)
  val afterThen = when {
    elseKeyword < 0 -> children.drop(thenIndex + 1)
    else -> children.subList(thenIndex + 1, elseKeyword)
  }
  val afterElse = when {
    elseKeyword < 0 -> emptyList()
    elseIndex < 0 -> throw Unsupported()
    else -> children.subList(elseKeyword + 1, elseIndex)
  }
  val endOfThen = afterThen.takeWhile { !it.hasLineBreakBefore }
  val beforeElse = afterThen.drop(endOfThen.size)
  val inlineAfterElse = afterElse.takeWhile(SyntaxNode::isInlineComment)
  val opening = afterCondition
    .firstOrNull()
    ?.takeIf { carried.isEmpty() && it.opensLine() }
  val elseComments = afterElse.drop(inlineAfterElse.size)
  val elseOpening = elseComments
    .firstOrNull()
    ?.takeIf {
      beforeElse.isEmpty() &&
          otherwise !is KtIfExpression &&
          it.opensLine()
    }
  val head = concat(text("if "), ifCondition(condition))
  val id = GroupId()
  val elseLeading = beforeElse + elseComments.filter { it != elseOpening }
  val elseHead = concat(
    text(" else "),
    Doc.Concat(
      inlineAfterElse.map {
        concat(comment(it), text(" "))
      }
    )
  )
  val elseDoc = when (otherwise) {
    null -> emptyDoc
    is KtIfExpression -> concat(
      elseHead,
      ifExpression(
        node = otherwise,
        breakWith = id,
        carried = elseLeading,
        endOfChain = endOfChain
      )
    )
    else -> concat(
      elseHead,
      branch(
        expression = otherwise,
        id = id,
        opening = elseOpening,
        leading = elseLeading,
        trailing = endOfChain
      )
    )
  }
  val thenDoc = branch(
    expression = then,
    id = id,
    opening = opening,
    leading = carried + afterCondition.filter { it != opening },
    trailing = when (otherwise) {
      null -> endOfThen + endOfChain
      else -> endOfThen
    }
  )
  if (node.parent?.elementType != KtNodeTypes.ELSE) {
    claimedComments += endOfChain
  }
  val doc = concat(head, text(" "), thenDoc, elseDoc)
  val long = node.parent?.elementType == KtNodeTypes.BLOCK &&
      (doc.flatWidth() ?: Int.MAX_VALUE) > SHORT_IF
  return Doc.Group(
    doc = doc,
    forceBreak = hasIfComments(node) || long,
    id = id,
    breakWith = listOfNotNull(breakWith)
  )
}

private fun DocBuilder.endOfChainComment(
  node: SyntaxNode
): SyntaxNode? {
  val expression = node as KtIfExpression
  if (!hasIfComments(node)) return null
  val last = generateSequence(expression) { it.`else` as? KtIfExpression }
    .last()
  if ((last.`else` ?: last.then) is KtBlockExpression) return null
  val parent = node.parent
  if (parent is KtBlockExpression && parent.parent is KtWhenEntry) {
    return null
  }
  if (parent !is KtBlockExpression && parent !is KtDeclaration) {
    return null
  }
  return node
    .nextSibling
    ?.let { next ->
      if (next.isWhitespace && '\n' !in next.text) {
        next.nextSibling
      } else {
        next
      }
    }
    ?.takeIf { it.elementType == KtTokens.EOL_COMMENT }
}

private fun SyntaxNode.opensLine() = elementType == KtTokens.EOL_COMMENT && !hasLineBreakBefore

private fun DocBuilder.hasIfComments(node: SyntaxNode): Boolean = ifComments.getOrPut(node) {
  node
        .significantChildren()
        .any(SyntaxNode::isComment) ||
      ((node as KtIfExpression).`else` as? KtIfExpression)?.let {
        hasIfComments(it)
      } == true
}

internal fun DocBuilder.ifBodyMeasured(
  node: SyntaxNode,
  doc: Doc
): Doc {
  val id = bodyParameterGroup ?: return doc
  val expression = node as KtIfExpression
  val firstLine = concat(
    text(" if "),
    ifCondition(expression.condition ?: return doc)
      .flat(),
    text(" {"),
    Doc.IfShortLine(
      maxWidth = SHORT_SIGNATURE,
      shortDoc = Doc.HardLine,
      longDoc = tooWide,
      measureExactly = true
    )
  )
  return Doc.IfGroupBreaks(
    id = id,
    breakDoc = doc,
    flatDoc = doc,
    undecidedDoc = when {
      expression.hasBlockBranch() -> firstLine
      else -> Doc.IfFits(
        measure = doc.flat(),
        flatDoc = doc,
        breakDoc = firstLine
      )
    }
  )
}

internal fun DocBuilder.whenExpression(node: SyntaxNode): Doc {
  val expression = node as KtWhenExpression
  val children = node.childList()
  val open = children.indexOfFirst { it.elementType == KtTokens.LBRACE }
  val close = children.indexOfLast { it.elementType == KtTokens.RBRACE }
  if (
    open !in 0 .. close ||
    children
      .subList(0, open)
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  val inner = children.subList(open + 1, close)
  val opening = openingComment(inner)
  val nodes = inner.drop(opening.size)
  val semicolons = nodes.filter { it.elementType == KtTokens.SEMICOLON }
  if (semicolons.any { it.previousSignificant() !is KtWhenEntry }) {
    throw Unsupported()
  }
  val entries = members(
    nodes = nodes - semicolons.toSet(),
    member = { entry ->
      when (entry.nextSignificant()?.elementType) {
        KtTokens.SEMICOLON -> concat(whenEntry(entry), text(";"))
        else -> whenEntry(entry)
      }
    }
  )
  return concat(
    whenHeader(expression),
    text(" {"),
    Doc.Concat(
      opening
        .filter(SyntaxNode::isComment)
        .map {
          concat(text(" "), comment(it))
        }
    ),
    indent(config.indent, Doc.HardLine, Doc.Concat(entries)),
    Doc.HardLine,
    text("}")
  )
}

internal fun DocBuilder.whenHeader(
  expression: KtWhenExpression
): Doc {
  val subject = expression
    .subjectVariable
    ?: expression.subjectExpression
    ?: return text("when")
  return concat(text("when ("), element(subject), text(")"))
}

private fun DocBuilder.whenEntry(node: SyntaxNode): Doc {
  val entry = node as? KtWhenEntry ?: throw Unsupported()
  val body = entry.expression ?: throw Unsupported()
  val children = node.significantChildren()
  val arrow = children.indexOfFirst { it.elementType == KtTokens.ARROW }
  if (
    arrow < 0 ||
    children
      .take(arrow)
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  val conditions = when {
    entry.isElse -> text("else")
    else -> {
      val parts = Doc.Concat(
        entry.conditions.flatMapIndexed { index, condition ->
          listOfNotNull(
            concat(text(","), line)
              .takeIf { index > 0 },
            whenCondition(condition)
          )
        }
      )
      Doc.Group(
        doc = parts,
        forceBreak = entry.conditions.size > 1
      )
    }
  }
  val guard = entry
    .guard
    ?.let(::whenGuard)
    ?: emptyDoc
  val bodyDoc = when (body) {
    is KtBlockExpression -> block(body)
    else -> element(body)
  }
  val afterArrow = children.drop(arrow + 1)
  val comments = afterArrow.takeWhile(SyntaxNode::isComment)
  if (
    afterArrow
      .drop(comments.size)
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  val sameLine = comments.takeWhile { !it.hasLineBreakBefore }
  val ownLine = comments.drop(sameLine.size)
  if (comments.isEmpty()) {
    return concat(
      conditions,
      guard,
      text(" -> "),
      Doc.AtLineIndent(bodyDoc)
    )
  }
  return concat(
    conditions,
    guard,
    text(" ->"),
    Doc.Concat(
      sameLine.map {
        concat(text(" "), comment(it))
      }
    ),
    indent(
      config.indent,
      Doc.HardLine,
      Doc.Concat(
        ownLine.flatMap {
          listOf(comment(it), Doc.HardLine)
        }
      ),
      bodyDoc
    )
  )
}

private fun DocBuilder.whenGuard(guard: KtWhenEntryGuard): Doc {
  if (
    guard
      .significantChildren()
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  val expression = guard.expression ?: throw Unsupported()
  val fallback = {
    concat(text(" if "), element(expression))
  }
  return supportedOr(fallback) {
    if (!expression.isLogical()) throw Unsupported()
    logicalWhenGroup(expression) { operands ->
      concat(
        text(" if"),
        indent(config.continuationIndent, line, operands)
      )
    }
  }
}

private fun DocBuilder.whenCondition(
  condition: KtWhenCondition
): Doc {
  if (
    condition
      .significantChildren()
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  return when (condition) {
    is KtWhenConditionWithExpression -> {
      val expression = condition.expression ?: throw Unsupported()
      when {
        expression.isLogical() -> logicalWhenCondition(expression)
        else -> element(expression)
      }
    }
    is KtWhenConditionIsPattern -> concat(
      text(if (condition.isNegated) "!is " else "is "),
      typeReference(condition.typeReference ?: throw Unsupported())
    )
    is KtWhenConditionInRange -> concat(
      text("${condition.operationReference.text} "),
      element(condition.rangeExpression ?: throw Unsupported())
    )
    else -> throw Unsupported()
  }
}

internal fun DocBuilder.forLoop(node: SyntaxNode): Doc {
  val loop = node as KtForExpression
  val parameter = loop.loopParameter ?: throw Unsupported()
  val range = loop.loopRange ?: throw Unsupported()
  val header = concat(lambdaParameter(parameter), text(" in "), element(range))
  return concat(
    text("for "),
    when (range) {
      is KtCallExpression -> concat(text("("), header, text(")"))
      else -> Doc.Group(
        concat(
          text("("),
          indent(config.indent, softLine, header),
          softLine,
          text(")")
        )
      )
    },
    text(" "),
    loopBody(node)
  )
}

internal fun DocBuilder.whileLoop(node: SyntaxNode): Doc {
  val loop = node as KtWhileExpression
  val condition = concat(
    text("while "),
    ifCondition(loop.condition ?: throw Unsupported())
  )
  return when {
    loop.body == null &&
        node
          .significantChildren()
          .none(SyntaxNode::isComment) -> condition
    else -> concat(condition, text(" "), loopBody(node))
  }
}

internal fun DocBuilder.doWhileLoop(node: SyntaxNode): Doc {
  val loop = node as KtDoWhileExpression
  return concat(
    text("do "),
    loopBody(node),
    text(" while "),
    ifCondition(loop.condition ?: throw Unsupported())
  )
}

private fun DocBuilder.loopBody(node: SyntaxNode): Doc {
  val body = (node as KtLoopExpression).body as? KtBlockExpression ?: throw Unsupported()
  val container = node
    .findChildByType(KtNodeTypes.BODY)
    ?: throw Unsupported()
  if ((node.significantChildren() + container.significantChildren()).any(SyntaxNode::isComment)) {
    throw Unsupported()
  }
  return block(body)
}

private fun DocBuilder.logicalWhenCondition(
  node: SyntaxNode
): Doc = supportedOr({ element(node) }) {
  logicalWhenGroup(node) { operands ->
    indent(config.continuationIndent, operands)
  }
}

private fun DocBuilder.logicalWhenGroup(
  node: SyntaxNode,
  wrap: (Doc) -> Doc
): Doc {
  val id = GroupId()
  val operands = logical(
    node = node,
    breakWith = id,
    nested = true,
    operandsBreakOnTheirOwn = true
  )
  return Doc.Group(
    doc = wrap(operands),
    forceBreak = node.logicalOperandCount() > 2 &&
        (operands.flatWidth() ?: Int.MAX_VALUE) > VERY_SHORT,
    id = id
  )
}

internal fun SyntaxNode.logicalOperandCount(): Int = when {
  isLogical() -> significantChildren()
    .filterNot(SyntaxNode::isComment)
    .let {
      it.first()
            .logicalOperandCount() +
          it.last()
            .logicalOperandCount()
    }
  isParenthesizedLogical() -> significantChildren()[1].logicalOperandCount()
  else -> 1
}

internal fun DocBuilder.tryExpression(node: SyntaxNode): Doc {
  val expression = node as KtTryExpression
  if (
    node.significantChildren()
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  return concat(
    text("try "),
    block(expression.tryBlock),
    Doc.Concat(expression.catchClauses.map(::catchClause)),
    expression
      .finallyBlock
      ?.let(::finallySection)
      ?: emptyDoc
  )
}

private fun DocBuilder.catchClause(clause: KtCatchClause): Doc {
  if (
    clause
      .significantChildren()
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  return concat(
    text(" catch "),
    parameters(clause.parameterList ?: throw Unsupported()),
    text(" "),
    block(clause.catchBody ?: throw Unsupported())
  )
}

private fun DocBuilder.finallySection(
  section: KtFinallySection
): Doc {
  if (
    section
      .significantChildren()
      .any(SyntaxNode::isComment)
  ) {
    throw Unsupported()
  }
  return concat(text(" finally "), block(section.finalExpression))
}

private fun KtIfExpression.hasBlockBranch(): Boolean {
  val branches = generateSequence(this) { it.`else` as? KtIfExpression }.flatMap {
    sequenceOf(
      it.then,
      it.`else`.takeUnless { branch -> branch is KtIfExpression }
    )
  }
  return branches.any { it is KtBlockExpression && it.statements.isNotEmpty() }
}

private fun DocBuilder.branch(
  expression: KtExpression,
  id: GroupId,
  opening: SyntaxNode? = null,
  leading: List<SyntaxNode> = emptyList(),
  trailing: List<SyntaxNode> = emptyList()
): Doc {
  val commented = opening != null || leading.isNotEmpty() || trailing.isNotEmpty()
  if (expression is KtBlockExpression) {
    if (commented) throw Unsupported()
    return block(expression)
  }
  if (expression.unwrapped() is KtBlockExpression) {
    throw Unsupported()
  }
  addBraceGroup(id)
  val doc = element(expression)
  return Doc.IfGroupBreaks(
    id = id,
    breakDoc = concat(
      text("{"),
      Doc.Concat(
        listOfNotNull(opening).map {
          concat(text(" "), comment(it))
        }
      ),
      indent(
        config.indent,
        Doc.HardLine,
        Doc.Concat(
          leading.map {
            concat(comment(it), Doc.HardLine)
          }
        ),
        doc,
        Doc.Concat(
          trailing.map {
            concat(text(" "), comment(it))
          }
        )
      ),
      Doc.HardLine,
      text("}")
    ),
    flatDoc = doc,
    undecidedDoc = concat(Doc.IfBreak(concat(text("{"), Doc.HardLine)), doc)
  )
}

private fun DocBuilder.ifCondition(
  node: SyntaxNode
): Doc = when {
  node is KtCallExpression -> concat(text("("), element(node), text(")"))
  else -> {
    val id = GroupId()
    Doc.Group(
      doc = concat(
        text("("),
        indent(
          config.indent,
          softLine,
          when {
            node.isLogical() -> logical(
              node = node,
              breakWith = id,
              nested = true
            )
            else -> element(node)
          }
        ),
        softLine,
        text(")")
      ),
      id = id
    )
  }
}

internal fun DocBuilder.jump(node: SyntaxNode): Doc {
  val parts = mutableListOf<Doc>()
  for (child in node.significantChildren()) {
    parts += when {
      child.isComment -> throw Unsupported()
      child.elementType is KtKeywordToken -> text(child.text)
      child is KtLabelReferenceExpression ||
          child.elementType == KtNodeTypes.LABEL_QUALIFIER -> text(child.text)
      else -> concat(text(" "), element(child))
    }
  }
  return Doc.Concat(parts)
}
