package com.siimkinks.kotlinformat.layout

import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCatchClause
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDoWhileExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFinallySection
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtLabelReferenceExpression
import org.jetbrains.kotlin.psi.KtLoopExpression
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtWhenCondition
import org.jetbrains.kotlin.psi.KtWhenConditionInRange
import org.jetbrains.kotlin.psi.KtWhenConditionIsPattern
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenEntry
import org.jetbrains.kotlin.psi.KtWhenEntryGuard
import org.jetbrains.kotlin.psi.KtWhenExpression
import org.jetbrains.kotlin.psi.KtWhileExpression

internal fun DocBuilder.ifExpression(
  node: ASTNode,
  breakWith: GroupId? = null,
  carried: List<ASTNode> = emptyList(),
  endOfChain: List<ASTNode> = listOfNotNull(endOfChainComment(node))
): Doc {
  val expression = node.psi as KtIfExpression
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
      .any(ASTNode::isComment)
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
  val inlineAfterElse = afterElse.takeWhile(ASTNode::isInlineComment)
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
  val head = concat(text("if "), ifCondition(condition.node))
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
        node = otherwise.node,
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
  if (node.treeParent?.elementType != KtNodeTypes.ELSE) {
    claimedComments += endOfChain
  }
  val doc = concat(head, text(" "), thenDoc, elseDoc)
  val long = node.treeParent?.elementType == KtNodeTypes.BLOCK &&
      (doc.flatWidth() ?: Int.MAX_VALUE) > SHORT_IF
  return Doc.Group(
    doc = doc,
    forceBreak = hasIfComments(node) || long,
    id = id,
    breakWith = listOfNotNull(breakWith)
  )
}

private fun DocBuilder.endOfChainComment(
  node: ASTNode
): ASTNode? {
  val expression = node.psi as KtIfExpression
  if (!hasIfComments(node)) return null
  val last = generateSequence(expression) { it.`else` as? KtIfExpression }
    .last()
  if ((last.`else` ?: last.then) is KtBlockExpression) return null
  val parent = node.treeParent.psi
  if (parent is KtBlockExpression && parent.parent is KtWhenEntry) {
    return null
  }
  if (parent !is KtBlockExpression && parent !is KtDeclaration) {
    return null
  }
  return node
    .treeNext
    ?.let { next ->
      if (next.isWhitespace && '\n' !in next.text) {
        next.treeNext
      } else {
        next
      }
    }
    ?.takeIf { it.elementType == KtTokens.EOL_COMMENT }
}

private fun ASTNode.opensLine() = elementType == KtTokens.EOL_COMMENT && !hasLineBreakBefore

private fun DocBuilder.hasIfComments(node: ASTNode): Boolean = ifComments.getOrPut(node) {
  node
        .significantChildren()
        .any(ASTNode::isComment) ||
      ((node.psi as KtIfExpression).`else` as? KtIfExpression)?.let {
        hasIfComments(it.node)
      } == true
}

internal fun DocBuilder.ifBodyMeasured(
  node: ASTNode,
  doc: Doc
): Doc {
  val id = bodyParameterGroup ?: return doc
  val expression = node.psi as KtIfExpression
  val firstLine = concat(
    text(" if "),
    ifCondition(expression.condition?.node ?: return doc)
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

internal fun DocBuilder.whenExpression(node: ASTNode): Doc {
  val expression = node.psi as KtWhenExpression
  val children = node.childList()
  val open = children.indexOfFirst { it.elementType == KtTokens.LBRACE }
  val close = children.indexOfLast { it.elementType == KtTokens.RBRACE }
  if (
    open !in 0 .. close ||
    children
      .subList(0, open)
      .any(ASTNode::isComment)
  ) {
    throw Unsupported()
  }
  val inner = children.subList(open + 1, close)
  val opening = openingComment(inner)
  val nodes = inner.drop(opening.size)
  val semicolons = nodes.filter { it.elementType == KtTokens.SEMICOLON }
  if (
    semicolons.any {
      it.previousSignificant()
        ?.psi !is KtWhenEntry
    }
  ) {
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
        .filter(ASTNode::isComment)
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
  return concat(text("when ("), element(subject.node), text(")"))
}

private fun DocBuilder.whenEntry(node: ASTNode): Doc {
  val entry = node.psi as? KtWhenEntry ?: throw Unsupported()
  val body = entry.expression ?: throw Unsupported()
  val children = node.significantChildren()
  val arrow = children.indexOfFirst { it.elementType == KtTokens.ARROW }
  if (
    arrow < 0 ||
    children
      .take(arrow)
      .any(ASTNode::isComment)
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
    is KtBlockExpression -> block(body.node)
    else -> element(body.node)
  }
  val afterArrow = children.drop(arrow + 1)
  val comments = afterArrow.takeWhile(ASTNode::isComment)
  if (
    afterArrow
      .drop(comments.size)
      .any(ASTNode::isComment)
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
      .node
      .significantChildren()
      .any(ASTNode::isComment)
  ) {
    throw Unsupported()
  }
  val expression = guard
    .getExpression()
    ?.node
    ?: throw Unsupported()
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
      .node
      .significantChildren()
      .any(ASTNode::isComment)
  ) {
    throw Unsupported()
  }
  return when (condition) {
    is KtWhenConditionWithExpression -> {
      val expression = condition.expression?.node ?: throw Unsupported()
      when {
        expression.isLogical() -> logicalWhenCondition(expression)
        else -> element(expression)
      }
    }
    is KtWhenConditionIsPattern -> concat(
      text(if (condition.isNegated) "!is " else "is "),
      typeReference(condition.typeReference?.node ?: throw Unsupported())
    )
    is KtWhenConditionInRange -> concat(
      text("${condition.operationReference.text} "),
      element(condition.rangeExpression?.node ?: throw Unsupported())
    )
    else -> throw Unsupported()
  }
}

internal fun DocBuilder.forLoop(node: ASTNode): Doc {
  val loop = node.psi as KtForExpression
  val parameter = loop.loopParameter ?: throw Unsupported()
  val range = loop.loopRange ?: throw Unsupported()
  val header = concat(
    lambdaParameter(parameter.node),
    text(" in "),
    element(range.node)
  )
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

internal fun DocBuilder.whileLoop(node: ASTNode): Doc {
  val loop = node.psi as KtWhileExpression
  val condition = concat(
    text("while "),
    ifCondition(loop.condition?.node ?: throw Unsupported())
  )
  return when {
    loop.body == null &&
        node
          .significantChildren()
          .none(ASTNode::isComment) -> condition
    else -> concat(condition, text(" "), loopBody(node))
  }
}

internal fun DocBuilder.doWhileLoop(node: ASTNode): Doc {
  val loop = node.psi as KtDoWhileExpression
  return concat(
    text("do "),
    loopBody(node),
    text(" while "),
    ifCondition(loop.condition?.node ?: throw Unsupported())
  )
}

private fun DocBuilder.loopBody(node: ASTNode): Doc {
  val body = (node.psi as KtLoopExpression).body as? KtBlockExpression ?: throw Unsupported()
  val container = node
    .findChildByType(KtNodeTypes.BODY)
    ?: throw Unsupported()
  if ((node.significantChildren() + container.significantChildren()).any(ASTNode::isComment)) {
    throw Unsupported()
  }
  return block(body.node)
}

private fun DocBuilder.logicalWhenCondition(node: ASTNode): Doc = supportedOr({ element(node) }) {
  logicalWhenGroup(node) { operands ->
    indent(config.continuationIndent, operands)
  }
}

private fun DocBuilder.logicalWhenGroup(
  node: ASTNode,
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

internal fun ASTNode.logicalOperandCount(): Int = when {
  isLogical() -> significantChildren()
    .filterNot(ASTNode::isComment)
    .let {
      it.first()
            .logicalOperandCount() +
          it.last()
            .logicalOperandCount()
    }
  isParenthesizedLogical() -> significantChildren()[1].logicalOperandCount()
  else -> 1
}

internal fun DocBuilder.tryExpression(node: ASTNode): Doc {
  val expression = node.psi as KtTryExpression
  if (
    node.significantChildren()
      .any(ASTNode::isComment)
  ) {
    throw Unsupported()
  }
  return concat(
    text("try "),
    block(expression.tryBlock.node),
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
      .node
      .significantChildren()
      .any(ASTNode::isComment)
  ) {
    throw Unsupported()
  }
  return concat(
    text(" catch "),
    parameters(clause.parameterList?.node ?: throw Unsupported()),
    text(" "),
    block(clause.catchBody?.node ?: throw Unsupported())
  )
}

private fun DocBuilder.finallySection(
  section: KtFinallySection
): Doc {
  if (
    section
      .node
      .significantChildren()
      .any(ASTNode::isComment)
  ) {
    throw Unsupported()
  }
  return concat(text(" finally "), block(section.finalExpression.node))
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
  opening: ASTNode? = null,
  leading: List<ASTNode> = emptyList(),
  trailing: List<ASTNode> = emptyList()
): Doc {
  val commented = opening != null || leading.isNotEmpty() || trailing.isNotEmpty()
  if (expression is KtBlockExpression) {
    if (commented) throw Unsupported()
    return block(expression.node)
  }
  addBraceGroup(id)
  val doc = element(expression.node)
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

private fun DocBuilder.ifCondition(node: ASTNode): Doc = when {
  node.psi is KtCallExpression -> concat(text("("), element(node), text(")"))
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

internal fun DocBuilder.jump(node: ASTNode): Doc {
  val parts = mutableListOf<Doc>()
  for (child in node.significantChildren()) {
    parts += when {
      child.isComment -> throw Unsupported()
      child.elementType is KtKeywordToken -> text(child.text)
      child.psi is KtLabelReferenceExpression ||
          child.elementType == KtNodeTypes.LABEL_QUALIFIER -> text(child.text)
      else -> concat(text(" "), element(child))
    }
  }
  return Doc.Concat(parts)
}
