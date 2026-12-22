package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtArrayAccessExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpressionWithTypeRHS
import com.siimkinks.kotlinformat.syntax.KtBlockExpression
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtContainerNode
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFunctionLiteral
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtIsExpression
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.KtLambdaArgument
import com.siimkinks.kotlinformat.syntax.KtLambdaExpression
import com.siimkinks.kotlinformat.syntax.KtLoopExpression
import com.siimkinks.kotlinformat.syntax.KtNameReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtNamedFunction
import com.siimkinks.kotlinformat.syntax.KtObjectLiteralExpression
import com.siimkinks.kotlinformat.syntax.KtParameter
import com.siimkinks.kotlinformat.syntax.KtParameterList
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.KtPostfixExpression
import com.siimkinks.kotlinformat.syntax.KtPrefixExpression
import com.siimkinks.kotlinformat.syntax.KtQualifiedExpression
import com.siimkinks.kotlinformat.syntax.KtStringTemplateExpression
import com.siimkinks.kotlinformat.syntax.KtThisExpression
import com.siimkinks.kotlinformat.syntax.KtTryExpression
import com.siimkinks.kotlinformat.syntax.KtTypeArgumentList
import com.siimkinks.kotlinformat.syntax.KtTypeReference
import com.siimkinks.kotlinformat.syntax.KtValueArgument
import com.siimkinks.kotlinformat.syntax.KtValueArgumentList
import com.siimkinks.kotlinformat.syntax.KtValueArgumentName
import com.siimkinks.kotlinformat.syntax.KtWhenConditionWithExpression
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.children
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtSingleValueToken
import org.jetbrains.kotlin.lexer.KtTokens

internal fun DocBuilder.call(
  node: SyntaxNode,
  argumentsId: GroupId? = null,
  lambdaId: GroupId? = null
): Doc {
  val children = node.significantChildren()
  val call = node as? KtCallExpression
  val values = call
    ?.values()
    .orEmpty()
  val nested = values.any { it.argumentExpression?.holdsMultiArgumentCall() == true }
  val id = argumentsId
    ?: GroupId().takeIf {
      nested ||
          values.size >= 2 ||
          (children.any { it is KtLambdaArgument } && children.any { it is KtValueArgumentList })
    }
  if (id != null) argumentGroups[node] = id
  val parts = mutableListOf<Doc>()
  for (child in children) {
    parts += when (child) {
      is KtTypeArgumentList -> typeList(child)
      is KtValueArgumentList -> bodyMeasured(
        doc = arguments(
          node = child,
          id = id
        )
        .let { doc ->
          when (id) {
            null -> doc
            else -> wideArguments(
              arguments = doc,
              id = id,
              call = call,
              nested = nested,
              callWidth = Doc
                .Concat(parts + doc)
                .flatWidth()
                ?: Int.MAX_VALUE
            )
          }
        },
        parameters = bodyParameters?.takeUnless {
          child.forcesBreak()
        },
        opening = "("
      )
      .let { doc ->
        when {
          child.forcesBreak() -> concat(
            firstLineMeasured(
              firstLine = text("("),
              parameters = bodyParameters
            ),
            doc
          )
          else -> doc
        }
      }
      is KtLambdaArgument -> concat(
        text(" "),
        bodyMeasured(
          doc = trailingLambda(
            node = child
              .significantChildren()
              .single(),
            breakWith = id,
            measuredWith = measuredWith.takeIf { id == null },
            id = lambdaId
          ),
          parameters = bodyParameters.takeIf { id == null },
          opening = "{"
        )
      )
      else -> when {
        parts.isEmpty() -> element(child)
        else -> throw Unsupported()
      }
    }
  }
  return Doc.Concat(parts)
}

internal fun DocBuilder.arguments(
  node: SyntaxNode,
  id: GroupId? = null,
  lastResort: Boolean = false
): Doc = measured(
  id = null,
  parameters = null,
  build = {
    val list = commaList(
      node = node,
      isItem = { it is KtValueArgument },
      item = ::argument,
      forceBreak = node.forcesBreak(),
      id = id,
      lastResort = lastResort
    )
    when {
      list is Doc.Group && node.forcesBreak() -> list.copy(forceBreak = true)
      else -> list
    }
  }
)

private fun DocBuilder.bodyMeasured(
  doc: Doc,
  parameters: KtParameterList?,
  opening: String = ""
): Doc {
  val id = parameters
    ?.let(parameterGroups::get)
    ?: return doc
  return Doc.IfGroupBreaks(
    id = id,
    breakDoc = doc,
    flatDoc = doc,
    undecidedDoc = Doc.IfShortLine(
      maxWidth = SHORT_SIGNATURE - opening.length,
      shortDoc = doc,
      longDoc = when {
        opening == "{" && doc.containsHardBreak() -> tooWide
        else -> doc.flat()
      },
      measureExactly = true
    )
  )
}

internal fun DocBuilder.firstLineMeasured(
  firstLine: Doc,
  parameters: KtParameterList?
): Doc {
  val id = parameters
    ?.let(parameterGroups::get)
    ?: return emptyDoc
  return Doc.IfGroupBreaks(
    id = id,
    breakDoc = emptyDoc,
    flatDoc = emptyDoc,
    undecidedDoc = concat(
      firstLine.flat(),
      Doc.IfShortLine(
        maxWidth = SHORT_SIGNATURE,
        shortDoc = Doc.HardLine,
        longDoc = tooWide,
        measureExactly = true
      )
    )
  )
}

private fun DocBuilder.wideArguments(
  arguments: Doc,
  id: GroupId,
  call: KtCallExpression?,
  nested: Boolean,
  callWidth: Int
): Doc = when {
  nested && callWidth > NESTED_CALL -> listOfNotNull(
    id,
    call?.wrappedCall()
      ?.let(argumentGroups::get)
  )
  .fold(arguments, Doc::withBrokenGroup)
  call != null &&
      call.values().size >= 2 &&
      callWidth > SHORT_SIGNATURE -> arguments.withBrokenGroup(id)
  else -> arguments
}

private fun KtCallExpression.values(): List<KtValueArgument> = valueArguments.filter { it !is KtLambdaArgument }

private fun SyntaxNode.holdsMultiArgumentCall(): Boolean = when (this) {
  is KtLambdaExpression,
  is KtObjectLiteralExpression,
  is KtStringTemplateExpression -> false
  is KtCallExpression -> values().size >= 2 ||
      children()
        .any { it.holdsMultiArgumentCall() }
  else -> children()
    .any { it.holdsMultiArgumentCall() }
}

private fun KtCallExpression.wrappedCall(): KtCallExpression? {
  val wrapped = values()
    .singleOrNull()
    ?.argumentExpression as? KtCallExpression
    ?: return null
  val arguments = wrapped.values()
  return wrapped.takeIf {
    arguments.size >= 2 &&
        arguments.any { it.argumentExpression.isCall() }
  }
}

private fun KtExpression?.isCall(): Boolean =
    this is KtCallExpression ||
    (this is KtQualifiedExpression && selectorExpression is KtCallExpression)

private fun SyntaxNode.isLambdaValueArgument(): Boolean {
  val argument = parent
  return argument is KtValueArgument && argument !is KtLambdaArgument
}

internal fun SyntaxNode.isActionLambda(): Boolean {
  val lambda = this as? KtLambdaExpression ?: return false
  return isAction(
    expression = lambda
      .bodyExpression
      ?.statements
      ?.singleOrNull(),
    parameters = lambda.functionLiteral.parameterNames()
  )
}

/**
 * `(a, b)` on one line when it fits, otherwise with every item on its own line and `)` on its own line. Comments
 * between items keep their order and placement: an own-line comment stays on its own line, an end-of-line comment stays
 * after its item or comma and breaks the list, and an inline `/* … */` stays attached to the item after it.
 */
internal fun DocBuilder.commaList(
  node: SyntaxNode,
  isItem: (SyntaxNode) -> Boolean,
  item: (SyntaxNode) -> Doc,
  forceBreak: Boolean,
  id: GroupId?,
  open: KtSingleValueToken = KtTokens.LPAR,
  close: KtSingleValueToken = KtTokens.RPAR,
  lastResort: Boolean = false,
  keyword: KtKeywordToken? = null
): Doc {
  val all = node.significantChildren()
  if (keyword != null && all.first().elementType != keyword) {
    return verbatim(node)
  }
  val leadingStart = when (keyword) {
    null -> 0
    else -> 1
  }
  var childrenStart = leadingStart
  if (keyword != null) {
    while (childrenStart < all.size && all[childrenStart].isComment) {
      childrenStart++
    }
  }
  val leading = all.subList(leadingStart, childrenStart)
  val children = all.subList(childrenStart, all.size)
  if (
    children.firstOrNull()?.elementType != open ||
    children.last().elementType != close
  ) {
    return verbatim(node)
  }
  val inner = children
    .subList(1, children.size - 1)
    .flatMap { listOf(it) + it.trailingComments() }
  var structureSize = 0
  for (index in inner.indices) {
    val child = inner[index]
    if (child.isComment) continue
    val wellFormed = when (structureSize % 2) {
      0 -> isItem(child)
      else -> child.elementType == KtTokens.COMMA
    }
    if (!wellFormed) return verbatim(node)
    structureSize++
  }
  if (structureSize == 0) {
    return when {
      inner.isEmpty() && keyword == null -> text("${open.value}${close.value}")
      else -> verbatim(node)
    }
  }

  val parts = mutableListOf<Doc>()
  var pendingBreak: Doc? = softLine
  var needsNewline = false
  var breaks = forceBreak
  var lastItemEnd = 0
  val lastItem = inner.indexOfLast(isItem)

  fun lineBreak() {
    parts += pendingBreak
      ?: when {
        needsNewline -> Doc.HardLine
        else -> text("")
      }
    pendingBreak = null
    needsNewline = false
  }
  for (index in inner.indices) {
    val child = inner[index]
    when {
      isItem(child) -> {
        lineBreak()
        parts += item(child)
        lastItemEnd = parts.size
        if (child.endsWithLineComment) {
          needsNewline = true
          breaks = true
        }
      }
      child.elementType == KtTokens.COMMA -> {
        if (index > lastItem) continue
        if (needsNewline) parts += Doc.HardLine
        parts += text(",")
        pendingBreak = line
        needsNewline = false
      }
      child.leadsItem &&
          inner
            .subList(index + 1, inner.size)
            .firstOrNull { !it.leadsItem }
            ?.let(isItem) == true -> {
              lineBreak()
              parts += concat(comment(child), text(" "))
            }
      child.hasLineBreakBefore -> {
        parts += pendingBreak ?: Doc.HardLine
        pendingBreak = null
        parts += comment(child)
        needsNewline = true
        breaks = true
      }
      else -> {
        parts += concat(text(" "), comment(child))
        if (
          child.elementType == KtTokens.EOL_COMMENT ||
          child.hasLineBreakAfter ||
          (child.nextSibling == null && child.parent?.hasLineBreakAfter == true)
        ) {
          needsNewline = true
          breaks = true
        }
      }
    }
  }
  if (config.trailingCommas) {
    parts.add(lastItemEnd, Doc.IfBreak(text(",")))
  }
  val group = Doc.Group(
    doc = concat(
      text(open.value),
      indent(config.indent, Doc.Concat(parts)),
      softLine,
      text(close.value)
    ),
    forceBreak = breaks,
    id = id,
    lastResort = lastResort
  )
  return when (keyword) {
    null -> group
    else -> concat(
      text(keyword.value),
      Doc.Concat(
        leading.map {
          concat(
            text(" "),
            comment(it),
            when {
              it.elementType == KtTokens.EOL_COMMENT || it.hasLineBreakAfter -> Doc.HardLine
              else -> text(" ")
            }
          )
        }
      ),
      group
    )
  }
}

private fun DocBuilder.argument(
  node: SyntaxNode
): Doc = supportedOr({ verbatim(node) }) {
  val parts = mutableListOf<Doc>()
  for (child in node.significantChildren()) {
    parts += when {
      child.isComment -> throw Unsupported()
      child is KtValueArgumentName -> text(child.text)
      child.elementType == KtTokens.EQ -> text(" = ")
      child.elementType == KtTokens.MUL -> text("*")
      else -> element(child)
    }
  }
  Doc.Concat(parts)
}

/**
 * A receiver followed by `.` or `?.` selectors. A chain with two or more calls or two or more safe calls puts every
 * link on its own line. A call receiver counts as a call unless a link always breaks, such as a block lambda, and no
 * link is a call with a trailing lambda whose name is longer than [SHORT_LAMBDA_CALL_NAME], or unless it has a single
 * link and the whole chain is at most [VERY_SHORT] wide. Any other chain does so only when its receiver and selectors,
 * up to each call's `(`, don't fit or when the group [breakWith] breaks. In a script, a chain whose links make at most
 * two calls instead stays on one line when the line up to the chain's end, or up to the `{` of a last lambda that
 * breaks, holds at most [SHORT_SIGNATURE] columns. The first link may stay on a plain name or `this` receiver when the
 * line so far is no wider than the continuation indent. When the receiver is a call whose arguments break, every link
 * starts its own line at the column of its `)`, and when it ends in a `}` on its own line, at the column of that `}`.
 * Also returns the id of that argument list or of the group that decides the `}`.
 */
internal fun DocBuilder.chain(
  node: SyntaxNode,
  breakWith: GroupId? = null
): Pair<Doc, GroupId?> {
  val links = ArrayDeque<Doc>()
  val heads = ArrayDeque<Doc>()
  val selectors = ArrayDeque<SyntaxNode>()
  val linkComments = ArrayDeque<List<SyntaxNode>>()
  var safeCalls = 0
  var receiver = node
  var suffix = ""
  while (true) {
    val operand = receiver.assertedOperand()
    if (operand != null) {
      suffix = "!!$suffix"
      receiver = operand
      continue
    }
    if (receiver !is KtQualifiedExpression) break
    val children = receiver.significantChildren()
    val operatorIndex = children.indexOfFirst {
      it.elementType == KtTokens.DOT ||
          it.elementType in KtTokens.ALL_SAFE_ACCESSES
    }
    val supported = operatorIndex >= 1 &&
        operatorIndex == children.size - 2 &&
        !children
          .first()
          .isComment &&
        !children
          .last()
          .isComment &&
        children
          .subList(1, operatorIndex)
          .all(SyntaxNode::isComment)
    if (!supported) throw Unsupported()
    val nested = children.first()
    val operator = children[operatorIndex]
    val selector = children.last()
    linkComments.addFirst(children.subList(1, operatorIndex))
    val selectorDoc = element(selector)
    links.addFirst(
      concat(
        text(operator.text),
        selectorDoc,
        text(suffix)
      )
    )
    heads.addFirst(
      concat(
        text(operator.text),
        when (selector) {
          is KtCallExpression -> callHead(selector)
          else -> concat(selectorDoc, text(suffix))
        }
      )
    )
    suffix = ""
    selectors.addFirst(selector)
    if (operator.elementType in KtTokens.ALL_SAFE_ACCESSES) {
      safeCalls++
    }
    receiver = nested
  }
  val (plainReceiver, receiverArguments, receiverBrace) = head(receiver)
  val hasComments = linkComments.any(List<SyntaxNode>::isNotEmpty)
  val (receiverDoc, commentedLinks) = when {
    hasComments -> {
      val (leading, trailing) = placedComments(linkComments)
      Doc.Concat(listOf(plainReceiver) + trailing[0]) to links.mapIndexed { index, link ->
        Doc.Concat(leading[index] + link + trailing[index + 1])
      }
    }
    else -> Doc.Concat(listOf(plainReceiver)) to links.map {
      Doc.Concat(listOf(it))
    }
  }
  val simpleReceiver = !hasComments &&
      (receiver is KtNameReferenceExpression || receiver is KtThisExpression) &&
      !node.hasSiblingChainOperand()
  val broken = commentedLinks.mapIndexed { index, link ->
    val brokenLink = indent(config.indent, Doc.HardLine, link)
    when {
      index == 0 && simpleReceiver -> Doc.IfShortLine(
        maxWidth = config.continuationIndent,
        shortDoc = group(indent(config.indent, softLine, link)),
        longDoc = brokenLink
      )
      else -> brokenLink
    }
  }
  val receiverCounts = receiver is KtCallExpression &&
      !node.isCondition() &&
      (
        (links.none(Doc::containsHardBreak) && selectors.none(::holdsShortScriptChain)) ||
        selectors.any(SyntaxNode::isLongLambdaCall)
      )
  val veryShort = receiverCounts &&
      selectors.size == 1 &&
      (
        Doc.Concat(listOf(plainReceiver) + links)
          .flatWidth()
          ?: Int.MAX_VALUE
      ) <= VERY_SHORT
  val receiverCalls = when {
    receiverCounts && !veryShort -> 1
    else -> 0
  }
  val linkCalls = selectors.count { it is KtCallExpression }
  if (veryShort && linkCalls == 1 && !file.isScript && !inTemplate) {
    veryShortChains += node
  }
  val firstLinkCall = selectors.indexOfFirst { it is KtCallExpression }
  val breaksByLinks = firstLinkCall >= 0 &&
      !node.isCondition() &&
      (
        selectors.size >= 3 ||
        selectors
          .drop(firstLinkCall + 1)
          .any { it !is KtCallExpression }
      )
  val breaksByCount = linkCalls + receiverCalls >= 2 || safeCalls >= 2 || breaksByLinks
  val shortInScript = breaksByCount &&
      linkCalls <= 2 &&
      !hasComments &&
      file.isScript &&
      links
        .dropLast(1)
        .none(Doc::containsHardBreak)
  if (shortInScript) shortScriptChains += node
  val alwaysBreaks = (breaksByCount && !shortInScript && !inTemplate) || hasComments
  val measure = when {
    shortInScript -> concat(
      chainFirstLine(
        links = links,
        lastSelector = selectors.last()
      ),
      Doc.IfShortLine(
        maxWidth = SHORT_SIGNATURE,
        shortDoc = emptyDoc,
        longDoc = tooWide,
        measureExactly = true
      )
    )
    else -> Doc.Concat(heads)
  }

  fun tail(brokenLinks: List<Doc>) = when {
    alwaysBreaks -> Doc.Concat(brokenLinks)
    else -> Doc.IfFits(
      measure = measure,
      flatDoc = Doc.Concat(links),
      breakDoc = Doc.Concat(brokenLinks),
      breakWith = listOfNotNull(breakWith)
    )
  }

  val tail = when (receiverBrace) {
    null -> tail(broken)
    else -> {
      val brokenTail = tail(broken)
      Doc.IfGroupBreaks(
        id = receiverBrace,
        breakDoc = Doc.Concat(
          commentedLinks.map {
            concat(Doc.HardLine, it)
          }
        ),
        flatDoc = brokenTail,
        undecidedDoc = brokenTail
      )
    }
  }
  val spansLines = receiverBrace != null &&
      receiverDoc.containsHardBreak() &&
      (alwaysBreaks || node.bodyOwner() is KtNamedFunction)
  val measured = when {
    spansLines -> braceLineMeasured(receiverDoc)
    alwaysBreaks -> firstLineMeasured(
      firstLine = receiverDoc,
      parameters = bodyParameters
    )
    else -> chainBodyMeasured(
      node = node,
      receiver = receiverDoc,
      measure = measure
    )
  }
  val receiverArgumentCount = (receiver as? KtCallExpression)
    ?.valueArguments
    ?.size
    ?: 0
  val fittedReceiver = when {
    receiverArguments == null || receiverArgumentCount < 2 -> receiverDoc
    else -> {
      val wideReceiver = Doc.IfFits(
        measure = concat(
          receiverDoc,
          Doc.IfShortLine(
            maxWidth = SHORT_SIGNATURE,
            shortDoc = emptyDoc,
            longDoc = tooWide,
            measureExactly = true
          )
        ),
        flatDoc = receiverDoc,
        breakDoc = receiverDoc.withBrokenGroup(receiverArguments)
      )
      when {
        alwaysBreaks -> wideReceiver
        else -> Doc.IfFits(
          measure = concat(receiverDoc, measure),
          flatDoc = receiverDoc,
          breakDoc = wideReceiver,
          breakWith = listOfNotNull(breakWith)
        )
      }
    }
  }
  return concat(
    measured,
    fittedReceiver,
    alignedAfter(
      arguments = receiverArguments,
      aligned = commentedLinks,
      otherwise = tail
    )
  ) to (receiverArguments ?: receiverBrace.takeIf { alwaysBreaks || breakWith != null })
}

internal fun DocBuilder.placedComments(
  groups: List<List<SyntaxNode>>
): Pair<List<List<Doc>>, List<List<Doc>>> {
  val leading = groups.map {
    mutableListOf<Doc>()
  }
  val trailing = (0 .. groups.size).map {
    mutableListOf<Doc>()
  }
  groups.forEachIndexed { index, comments ->
    var ownLine = false
    comments.forEach { comment ->
      if (comment.hasLineBreakBefore) ownLine = true
      when {
        ownLine -> leading[index] += concat(comment(comment), Doc.HardLine)
        else -> trailing[index] += concat(text(" "), comment(comment))
      }
    }
  }
  return leading to trailing
}

private fun DocBuilder.braceLineMeasured(receiver: Doc): Doc {
  val id = bodyParameterGroup ?: return emptyDoc
  return Doc.IfGroupBreaks(
    id = id,
    breakDoc = emptyDoc,
    flatDoc = emptyDoc,
    undecidedDoc = Doc.ShortFirstLine(
      maxWidth = SHORT_SIGNATURE,
      doc = receiver
    )
  )
}

private fun DocBuilder.chainBodyMeasured(
  node: SyntaxNode,
  receiver: Doc,
  measure: Doc
): Doc {
  val id = bodyParameterGroup
  if (id == null || node.bodyOwner() !is KtNamedFunction) {
    return emptyDoc
  }
  return Doc.IfGroupBreaks(
    id = id,
    breakDoc = emptyDoc,
    flatDoc = emptyDoc,
    undecidedDoc = Doc.IfFits(
      measure = concat(
        receiver,
        Doc.IfShortLine(
          maxWidth = SHORT_SIGNATURE,
          shortDoc = Doc.HardLine,
          longDoc = measure,
          measureExactly = true
        )
      ),
      flatDoc = emptyDoc,
      breakDoc = Doc.IfFits(
        measure = receiver,
        flatDoc = tooWide,
        breakDoc = emptyDoc
      )
    )
  )
}

private fun SyntaxNode.bodyOwner(): SyntaxNode? = generateSequence(this) { current ->
  current.parent?.takeIf { it.wrappedOperand() == current }
}
.last()
.parent

private fun DocBuilder.holdsShortScriptChain(
  selector: SyntaxNode
) = shortScriptChains.any {
  selector.textRange.contains(it.textRange)
}

private fun DocBuilder.chainFirstLine(
  links: List<Doc>,
  lastSelector: SyntaxNode
): Doc {
  val last = links.last()
  if (!last.containsHardBreak() || lastSelector !is KtCallExpression) {
    return Doc.Concat(links)
  }
  val children = lastSelector.significantChildren()
  val call = children
    .takeWhile { it !is KtLambdaArgument }
    .map { child ->
      when (child) {
        is KtTypeArgumentList -> typeList(child)
        is KtValueArgumentList -> when {
          child.forcesBreak() -> text("(")
          else -> arguments(child)
        }
        else -> element(child)
      }
    }
  val opening = when {
    children.any { it is KtLambdaArgument } -> text(" {")
    else -> text("")
  }
  val operator = checkNotNull(lastSelector.parent)
    .significantChildren()
    .last {
      it.elementType == KtTokens.DOT ||
          it.elementType in KtTokens.ALL_SAFE_ACCESSES
    }
  return Doc.Concat(links.dropLast(1) + text(operator.text) + call + opening)
}

/** [aligned], each on its own line at the column of `)`, when the argument list [arguments] breaks. */
internal fun alignedAfter(
  arguments: GroupId?,
  aligned: List<Doc>,
  otherwise: Doc
): Doc = when (arguments) {
  null -> otherwise
  else -> Doc.IfGroupBreaks(
    id = arguments,
    breakDoc = Doc.Concat(
      aligned.map {
        concat(Doc.HardLine, it)
      }
    ),
    flatDoc = otherwise,
    undecidedDoc = otherwise
  )
}

internal data class Head(
  val doc: Doc,
  val arguments: GroupId? = null,
  val brace: GroupId? = null
)

/**
 * The receiver of a chain or first operand of an elvis, with the id of its argument list if it ends in one, or of a
 * group that breaks when it ends in a `}` on its own line: a lambda that breaks, or an `if`, `when`, `try` or object
 * literal that spans lines. Behind `!!`, an index that stays on one line or parentheses, the inner bracket's id is
 * reported as a brace, so it moves the links without making the chain break.
 */
internal fun DocBuilder.head(node: SyntaxNode): Head {
  if (node.isParenthesizedLogical()) {
    val (doc, id) = parenthesizedLogical(node)
    return Head(
      doc = doc,
      arguments = id
    )
  }
  suffixedHead(node)?.let {
    return it
  }
  val last = node
    .significantChildren()
    .last()
  val id = GroupId()
  return when {
    node is KtWhenExpression ||
        node is KtTryExpression ||
        node is KtIfExpression ||
        node is KtObjectLiteralExpression -> {
          val doc = element(node)
          when {
            doc.endsWithBraceLine() -> Head(
              doc = concat(
                doc,
                Doc.Group(
                  doc = emptyDoc,
                  forceBreak = true,
                  id = id
                )
              ),
              brace = id
            )
            else -> Head(doc)
          }
        }
    node is KtLambdaExpression -> supportedOr({ Head(verbatim(node)) }) {
      val doc = lambda(
        node = node,
        groupId = id
      )
      Head(
        doc = doc,
        brace = id
      )
    }
    node !is KtCallExpression -> Head(element(node))
    last is KtValueArgumentList -> supportedOr({ Head(verbatim(node)) }) {
      val doc = call(
        node = node,
        argumentsId = id
      )
      Head(
        doc = doc,
        arguments = id
      )
    }
    last is KtLambdaArgument -> supportedOr({ Head(verbatim(node)) }) {
      val argumentsId = GroupId().takeIf {
        node.significantChildren()
          .any { it is KtValueArgumentList }
      }
      val doc = call(
        node = node,
        argumentsId = argumentsId,
        lambdaId = id
      )
      Head(
        doc = doc,
        brace = id
      )
    }
    else -> Head(element(node))
  }
}

private fun DocBuilder.suffixedHead(node: SyntaxNode): Head? {
  val children = node.significantChildren()
  if (children.any(SyntaxNode::isComment)) return null
  val inner = when (node) {
    is KtPostfixExpression if children.size == 2 && children[1].text == "!!" -> children[0]
    is KtArrayAccessExpression if
        children.size == 2 &&
        children[1].elementType == KtNodeTypes.INDICES -> children[0]
    is KtParenthesizedExpression if children.size == 3 && !children[1].isLogical() -> children[1]
    else -> return null
  }
  if (inner !is KtExpression) return null
  val head = head(inner)
  val bracket = head.arguments ?: head.brace
  return when (node) {
    is KtPostfixExpression -> head.copy(
      doc = concat(head.doc, text("!!")),
      arguments = null,
      brace = bracket
    )
    is KtParenthesizedExpression if bracket == null -> GroupId().let { id ->
      Head(
        doc = parenthesized(
          node = node,
          id = id
        ),
        arguments = id
      )
    }
    is KtParenthesizedExpression -> head.copy(
      doc = concat(text("("), head.doc, text(")")),
      arguments = null,
      brace = bracket
    )
    else -> {
      val indicesId = GroupId()
      val indices = brackets(
        node = children[1],
        id = indicesId
      )
      when {
        bracket == null || (indices as? Doc.Group)?.id != indicesId -> Head(concat(head.doc, indices))
        else -> {
          val id = GroupId()
          head.copy(
            doc = concat(
              head.doc,
              indices,
              Doc.IfGroupBreaks(
                id = indicesId,
                breakDoc = emptyDoc,
                flatDoc = Doc.IfGroupBreaks(
                  id = bracket,
                  breakDoc = Doc.Group(
                    doc = emptyDoc,
                    forceBreak = true,
                    id = id
                  ),
                  flatDoc = emptyDoc
                )
              )
            ),
            arguments = null,
            brace = id
          )
        }
      }
    }
  }
}

internal fun DocBuilder.callHead(node: SyntaxNode): Doc {
  val children = node.significantChildren()
  val head = children
    .takeWhile { it !is KtValueArgumentList && it !is KtLambdaArgument }
    .map { child ->
      when (child) {
        is KtTypeArgumentList -> typeList(child).flat()
        else -> element(child).flat()
      }
    }
  val opening = when {
    children.any { it is KtValueArgumentList } -> text("(")
    children.any { it is KtLambdaArgument } -> text(" {")
    else -> text("")
  }
  return Doc.Concat(head + opening)
}

private fun DocBuilder.lambdaParameters(node: SyntaxNode): Doc {
  if (
    node.comments()
      .isNotEmpty()
  ) {
    return verbatim(node)
  }
  val parameters = node
    .significantChildren()
    .filter { it is KtParameter }
  return Doc
    .Concat(
      parameters.flatMapIndexed { index, parameter ->
        listOfNotNull(
          text(", ")
            .takeIf { index > 0 },
          lambdaParameter(parameter)
        )
      }
    )
    .flat()
}

internal fun DocBuilder.lambdaParameter(node: SyntaxNode): Doc {
  val destructuring = (node as KtParameter).destructuringDeclaration ?: return parameter(node)
  val type = node.typeReference
  val entries = destructuring.entries.map { it.text.collapseWhitespace() }
  val childCount = when (type) {
    null -> 1
    else -> 3
  }
  val supported = destructuring.isParenthesizedNames &&
      destructuring
        .comments()
        .isEmpty() &&
      entries.none { ':' in it } &&
      node
        .significantChildren()
        .size == childCount
  if (!supported) return verbatim(node)
  return concat(
    text(
      entries.joinToString(
        prefix = "(",
        postfix = ")"
      )
    ),
    when (type) {
      null -> text("")
      else -> concat(text(": "), typeReference(type))
    }
  )
}

internal fun DocBuilder.trailingLambda(
  node: SyntaxNode,
  breakWith: GroupId?,
  measuredWith: GroupId? = null,
  id: GroupId? = null
): Doc = supportedOr({ verbatim(node) }) {
  when (node) {
    is KtLambdaExpression -> lambda(
      node = node,
      breakWith = breakWith,
      measuredWith = measuredWith,
      groupId = id
    )
    is KtLabeledExpression -> labeled(
      node = node,
      breakWith = breakWith,
      measuredWith = measuredWith,
      id = id
    )
    is KtAnnotatedExpression -> annotated(
      node = node,
      lambdaId = id
    )
    else -> element(node)
  }
}

internal fun DocBuilder.labeled(
  node: SyntaxNode,
  breakWith: GroupId? = null,
  measuredWith: GroupId? = null,
  id: GroupId? = null
): Doc {
  val children = node.significantChildren()
  if (children.size != 2 || children[0] !is KtContainerNode) {
    throw Unsupported()
  }
  if (children[1] is KtLoopExpression) {
    return concat(text("${children[0].text} "), element(children[1]))
  }
  if (children[1] !is KtLambdaExpression) throw Unsupported()
  return concat(
    text(children[0].text),
    lambda(
      node = children[1],
      breakWith = breakWith,
      measuredWith = measuredWith,
      groupId = id
    )
  )
}

internal fun DocBuilder.lambdaHead(node: SyntaxNode): Doc {
  val parameters = (node as KtLambdaExpression).functionLiteral.valueParameterList ?: return text("{")
  return concat(text("{ "), lambdaParameters(parameters), text(" ->"))
}

/**
 * With [breakWith], the body also goes on its own lines when that group, the call's arguments, breaks. A body that is a
 * single `&&` or `||` expression breaks after every operator when the lambda breaks. A body that does work rather than
 * compute a value from the parameters always goes on its own lines, see [isAction].
 */
internal fun DocBuilder.lambda(
  node: SyntaxNode,
  breakWith: GroupId? = null,
  measuredWith: GroupId? = null,
  groupId: GroupId? = null
): Doc {
  val literal = node
    .significantChildren()
    .singleOrNull { it is KtFunctionLiteral }
    ?: throw Unsupported()
  val children = literal.significantChildren()
  if (
    children.first().elementType != KtTokens.LBRACE ||
    children.last().elementType != KtTokens.RBRACE
  ) {
    throw Unsupported()
  }
  val header = mutableListOf(text("{"))
  var body: SyntaxNode? = null
  for (child in children.subList(1, children.size - 1)) {
    when {
      child is KtParameterList -> header += concat(text(" "), lambdaParameters(child))
      child.elementType == KtTokens.ARROW -> header += text(" ->")
      child is KtBlockExpression -> body = child
      else -> throw Unsupported()
    }
  }
  val bodyChildren = body
    ?.childList()
    .orEmpty()
  val opening = when {
    body?.hasLineBreakBefore == false -> openingComment(bodyChildren)
    else -> emptyList()
  }
  opening
    .filter(SyntaxNode::isComment)
    .forEach {
      header += concat(text(" "), comment(it))
    }
  val id = groupId ?: GroupId()
  val single = bodyChildren
    .drop(opening.size)
    .singleOrNull { !it.isWhitespace && it.textLength > 0 }
  val action = isAction(
    expression = single as? KtExpression,
    parameters = (literal as KtFunctionLiteral).parameterNames()
  )
  val statements = measured(
    id = breakWith ?: measuredWith,
    parameters = null,
    build = {
      members(
        nodes = bodyChildren.drop(opening.size),
        member = { statement ->
          when {
            statement == single && statement.isLogical() -> supportedOr({ verbatim(statement) }) {
              logical(
                node = statement,
                breakWith = id
              )
            }
            else -> element(statement)
          }
        }
      )
    }
  )
  if (statements.isEmpty()) {
    return when {
      opening.isNotEmpty() && groupId != null -> Doc.Group(
        doc = concat(Doc.Concat(header), Doc.HardLine, text("}")),
        forceBreak = true,
        id = groupId
      )
      opening.isNotEmpty() -> concat(Doc.Concat(header), Doc.HardLine, text("}"))
      header.size == 1 -> text("{}")
      else -> Doc.Concat(header + text(" }"))
    }
  }
  val bodyLine = when {
    breakWith != null -> Doc.IfGroupBreaks(
      id = breakWith,
      breakDoc = Doc.HardLine,
      flatDoc = line,
      undecidedDoc = line.takeIf {
        single != null &&
            !action &&
            node.isTrailingLambdaOfCallWithOneArgument()
      }
    )
    measuredWith != null -> Doc.IfGroupBreaks(
      id = measuredWith,
      breakDoc = line,
      flatDoc = line
    )
    else -> line
  }
  return Doc.Group(
    doc = concat(
      Doc.Concat(header),
      indent(config.indent, bodyLine, Doc.Concat(statements)),
      bodyLine,
      text("}")
    ),
    forceBreak = (action && !node.isLambdaValueArgument()) ||
        opening.isNotEmpty() ||
        bodyChildren.any(SyntaxNode::endsWithLineComment) ||
        bodyChildren
          .firstOrNull { !it.isWhitespace }
          ?.isComment == true,
    id = id,
    breakWith = listOfNotNull(breakWith)
  )
}

/** A `//` comment on the same line as an opening brace, returned with any whitespace before it. */
internal fun openingComment(
  inner: List<SyntaxNode>
): List<SyntaxNode> {
  val first = inner.indexOfFirst { !it.isWhitespace }
  val leading = inner.take(first.coerceAtLeast(0))
  return when {
    first < 0 ||
        inner[first].elementType != KtTokens.EOL_COMMENT ||
        leading.any { '\n' in it.text } -> emptyList()
    else -> inner.take(first + 1)
  }
}

internal fun DocBuilder.doubleColon(node: SyntaxNode): Doc {
  val parts = mutableListOf<Doc>()
  for (child in node.significantChildren()) {
    parts += when {
      child.isComment -> throw Unsupported()
      child.elementType == KtTokens.COLONCOLON -> text("::")
      child.elementType == KtTokens.QUEST ||
          child.elementType == KtTokens.CLASS_KEYWORD -> text(child.text)
      child is KtExpression -> element(child)
      else -> throw Unsupported()
    }
  }
  return Doc.Concat(parts)
}

internal fun DocBuilder.arrayAccess(node: SyntaxNode): Doc {
  val children = node.significantChildren()
  if (
    children.size != 2 ||
    children[0] !is KtExpression ||
    children[1].elementType != KtNodeTypes.INDICES
  ) {
    throw Unsupported()
  }
  return concat(element(children[0]), brackets(children[1]))
}

internal fun DocBuilder.brackets(
  node: SyntaxNode,
  id: GroupId? = null
): Doc = measured(
  id = null,
  parameters = null,
  build = {
    commaList(
      node = node,
      isItem = { it is KtExpression },
      item = ::element,
      forceBreak = false,
      id = id,
      open = KtTokens.LBRACKET,
      close = KtTokens.RBRACKET
    )
  }
)

internal fun DocBuilder.superExpression(node: SyntaxNode): Doc = Doc.Concat(
  node.significantChildren()
    .map { child ->
      when {
        child.isComment -> throw Unsupported()
        child is KtTypeReference -> typeReference(child)
        else -> text(child.text)
      }
    }
)

private fun SyntaxNode.hasSiblingChainOperand(): Boolean {
  var logical: SyntaxNode? = null
  var parent = parent
  while (
    parent != null &&
    (parent.isOperatorExpression() || parent is KtParenthesizedExpression)
  ) {
    if (parent.isLogical()) logical = parent
    parent = parent.parent
  }
  return (logical as? KtExpression).chainOperandCount() >= 2
}

private fun KtExpression?.chainOperandCount(): Int = when {
  this is KtBinaryExpression && isLogical() -> left.chainOperandCount() + right.chainOperandCount()
  this is KtParenthesizedExpression -> expression.chainOperandCount()
  startsWithChain() -> 1
  else -> 0
}

private fun KtExpression?.startsWithChain(): Boolean = when (this) {
  is KtQualifiedExpression -> true
  is KtBinaryExpression -> left.startsWithChain()
  is KtIsExpression -> leftHandSide.startsWithChain()
  is KtBinaryExpressionWithTypeRHS -> left.startsWithChain()
  is KtPrefixExpression -> baseExpression.startsWithChain()
  is KtPostfixExpression -> baseExpression.startsWithChain()
  else -> false
}

private fun SyntaxNode.isCondition(): Boolean {
  var current = this
  var parent = parent
  while (
    parent != null &&
    (parent.isOperatorExpression() || parent is KtParenthesizedExpression)
  ) {
    current = parent
    parent = parent.parent
  }
  return parent?.elementType == KtNodeTypes.CONDITION ||
      parent is KtWhenConditionWithExpression ||
      (parent as? KtWhenExpression)?.subjectExpression == current
}

private fun SyntaxNode.isOperatorExpression() =
    (this is KtBinaryExpression && operationToken !in KtTokens.ALL_ASSIGNMENTS) ||
    this is KtPrefixExpression ||
    this is KtIsExpression ||
    this is KtBinaryExpressionWithTypeRHS
