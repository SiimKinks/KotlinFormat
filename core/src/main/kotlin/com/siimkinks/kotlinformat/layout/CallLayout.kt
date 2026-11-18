package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.parse.comments
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtSingleValueToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtContainerNode
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtLoopExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectLiteralExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtParameterList
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtTypeArgumentList
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtValueArgumentList
import org.jetbrains.kotlin.psi.KtValueArgumentName
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenExpression

internal fun DocBuilder.call(
  node: ASTNode,
  argumentsId: GroupId? = null,
  lambdaId: GroupId? = null
): Doc {
  val children = node.significantChildren()
  val call = node.psi as? KtCallExpression
  val values = call
    ?.values()
    .orEmpty()
  val nested = values.any {
    it.getArgumentExpression()
      ?.holdsMultiArgumentCall() == true
  }
  val id = argumentsId
    ?: GroupId().takeIf {
      nested ||
          values.size >= 2 ||
          (children.any { it.psi is KtLambdaArgument } && children.any { it.psi is KtValueArgumentList })
    }
  if (id != null) argumentGroups[node] = id
  val parts = mutableListOf<Doc>()
  for (child in children) {
    parts += when (child.psi) {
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
  node: ASTNode,
  id: GroupId? = null,
  lastResort: Boolean = false
): Doc = measured(
  id = null,
  parameters = null,
  build = {
    val list = commaList(
      node = node,
      isItem = { it.psi is KtValueArgument },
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
    ?.node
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
    ?.node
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
      ?.node
      ?.let(argumentGroups::get)
  )
  .fold(arguments, Doc::withBrokenGroup)
  call != null &&
      call.values().size >= 2 &&
      callWidth > SHORT_SIGNATURE -> arguments.withBrokenGroup(id)
  else -> arguments
}

private fun KtCallExpression.values(): List<KtValueArgument> = valueArguments.filter { it !is KtLambdaArgument }

private fun PsiElement.holdsMultiArgumentCall(): Boolean = when (this) {
  is KtLambdaExpression,
  is KtObjectLiteralExpression,
  is KtStringTemplateExpression -> false
  is KtCallExpression -> values().size >= 2 ||
      children.any { it.holdsMultiArgumentCall() }
  else -> children.any { it.holdsMultiArgumentCall() }
}

private fun KtCallExpression.wrappedCall(): KtCallExpression? {
  val wrapped = values()
    .singleOrNull()
    ?.getArgumentExpression() as? KtCallExpression
    ?: return null
  val arguments = wrapped.values()
  return wrapped.takeIf {
    arguments.size >= 2 &&
        arguments.any {
          it.getArgumentExpression()
            .isCall()
        }
  }
}

private fun KtExpression?.isCall(): Boolean =
    this is KtCallExpression ||
    (this is KtQualifiedExpression && selectorExpression is KtCallExpression)

private fun ASTNode.isLambdaValueArgument(): Boolean {
  val argument = treeParent.psi
  return argument is KtValueArgument && argument !is KtLambdaArgument
}

internal fun ASTNode.isActionLambda(): Boolean {
  val lambda = psi as? KtLambdaExpression ?: return false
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
  node: ASTNode,
  isItem: (ASTNode) -> Boolean,
  item: (ASTNode) -> Doc,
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
  val inner = children.subList(1, children.size - 1)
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
          child.hasLineBreakAfter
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

private fun DocBuilder.argument(node: ASTNode): Doc = supportedOr({ verbatim(node) }) {
  val parts = mutableListOf<Doc>()
  for (child in node.significantChildren()) {
    parts += when {
      child.isComment -> throw Unsupported()
      child.psi is KtValueArgumentName -> text(child.text)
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
  node: ASTNode,
  breakWith: GroupId? = null
): Pair<Doc, GroupId?> {
  val links = ArrayDeque<Doc>()
  val heads = ArrayDeque<Doc>()
  val selectors = ArrayDeque<ASTNode>()
  val linkComments = ArrayDeque<List<ASTNode>>()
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
    if (receiver.psi !is KtQualifiedExpression) break
    val children = receiver.significantChildren()
    val operatorIndex = children.indexOfFirst {
      it.elementType == KtTokens.DOT ||
          it.elementType == KtTokens.SAFE_ACCESS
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
          .all(ASTNode::isComment)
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
        when (selector.psi) {
          is KtCallExpression -> callHead(selector)
          else -> concat(selectorDoc, text(suffix))
        }
      )
    )
    suffix = ""
    selectors.addFirst(selector)
    if (operator.elementType == KtTokens.SAFE_ACCESS) safeCalls++
    receiver = nested
  }
  val (plainReceiver, receiverArguments, receiverBrace) = head(receiver)
  val hasComments = linkComments.any(List<ASTNode>::isNotEmpty)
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
      (receiver.psi is KtNameReferenceExpression || receiver.psi is KtThisExpression) &&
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
  val receiverCounts = receiver.psi is KtCallExpression &&
      !node.isCondition() &&
      (
        (links.none(Doc::containsHardBreak) && selectors.none(::holdsShortScriptChain)) ||
        selectors.any(ASTNode::isLongLambdaCall)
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
  val linkCalls = selectors.count { it.psi is KtCallExpression }
  if (veryShort && linkCalls == 1 && !file.isScript() && !inTemplate) {
    veryShortChains += node
  }
  val firstLinkCall = selectors.indexOfFirst { it.psi is KtCallExpression }
  val breaksByLinks = firstLinkCall >= 0 &&
      !node.isCondition() &&
      (
        selectors.size >= 3 ||
        selectors
          .drop(firstLinkCall + 1)
          .any { it.psi !is KtCallExpression }
      )
  val breaksByCount = linkCalls + receiverCalls >= 2 || safeCalls >= 2 || breaksByLinks
  val shortInScript = breaksByCount &&
      linkCalls <= 2 &&
      !hasComments &&
      file.isScript() &&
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
      (
        alwaysBreaks ||
        node
          .bodyOwner()
          ?.psi is KtNamedFunction
      )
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
  val receiverArgumentCount = (receiver.psi as? KtCallExpression)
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
  groups: List<List<ASTNode>>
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
  node: ASTNode,
  receiver: Doc,
  measure: Doc
): Doc {
  val id = bodyParameterGroup
  if (id == null || node.bodyOwner()?.psi !is KtNamedFunction) {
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

private fun ASTNode.bodyOwner(): ASTNode? = generateSequence(this) { current ->
  current.treeParent?.takeIf { it.wrappedOperand() == current }
}
.last()
.treeParent

private fun DocBuilder.holdsShortScriptChain(
  selector: ASTNode
) = shortScriptChains.any {
  selector.textRange.contains(it.textRange)
}

private fun DocBuilder.chainFirstLine(
  links: List<Doc>,
  lastSelector: ASTNode
): Doc {
  val last = links.last()
  if (
    !last.containsHardBreak() ||
    lastSelector.psi !is KtCallExpression
  ) {
    return Doc.Concat(links)
  }
  val children = lastSelector.significantChildren()
  val call = children
    .takeWhile { it.psi !is KtLambdaArgument }
    .map { child ->
      when (child.psi) {
        is KtTypeArgumentList -> typeList(child)
        is KtValueArgumentList -> when {
          child.forcesBreak() -> text("(")
          else -> arguments(child)
        }
        else -> element(child)
      }
    }
  val opening = when {
    children.any { it.psi is KtLambdaArgument } -> text(" {")
    else -> text("")
  }
  val operator = lastSelector
    .treeParent
    .significantChildren()
    .last {
      it.elementType == KtTokens.DOT ||
          it.elementType == KtTokens.SAFE_ACCESS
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
internal fun DocBuilder.head(node: ASTNode): Head {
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
    .psi
  val id = GroupId()
  return when {
    node.psi is KtWhenExpression ||
        node.psi is KtTryExpression ||
        node.psi is KtIfExpression ||
        node.psi is KtObjectLiteralExpression -> {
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
    node.psi is KtLambdaExpression -> supportedOr({ Head(verbatim(node)) }) {
      val doc = lambda(
        node = node,
        groupId = id
      )
      Head(
        doc = doc,
        brace = id
      )
    }
    node.psi !is KtCallExpression -> Head(element(node))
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
          .any { it.psi is KtValueArgumentList }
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

private fun DocBuilder.suffixedHead(node: ASTNode): Head? {
  val children = node.significantChildren()
  if (children.any(ASTNode::isComment)) return null
  val inner = when (node.psi) {
    is KtPostfixExpression if children.size == 2 && children[1].text == "!!" -> children[0]
    is KtArrayAccessExpression if
        children.size == 2 &&
        children[1].elementType == KtNodeTypes.INDICES -> children[0]
    is KtParenthesizedExpression if children.size == 3 && !children[1].isLogical() -> children[1]
    else -> return null
  }
  if (inner.psi !is KtExpression) return null
  val head = head(inner)
  val bracket = head.arguments ?: head.brace
  return when (node.psi) {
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

internal fun DocBuilder.callHead(node: ASTNode): Doc {
  val children = node.significantChildren()
  val head = children
    .takeWhile { it.psi !is KtValueArgumentList && it.psi !is KtLambdaArgument }
    .map { child ->
      when (child.psi) {
        is KtTypeArgumentList -> typeList(child).flat()
        else -> element(child).flat()
      }
    }
  val opening = when {
    children.any { it.psi is KtValueArgumentList } -> text("(")
    children.any { it.psi is KtLambdaArgument } -> text(" {")
    else -> text("")
  }
  return Doc.Concat(head + opening)
}

private fun DocBuilder.lambdaParameters(node: ASTNode): Doc {
  if (
    node.comments()
      .isNotEmpty()
  ) {
    return verbatim(node)
  }
  val parameters = node
    .significantChildren()
    .filter { it.psi is KtParameter }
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

internal fun DocBuilder.lambdaParameter(node: ASTNode): Doc {
  val destructuring = (node.psi as KtParameter).destructuringDeclaration ?: return parameter(node)
  val type = (node.psi as KtParameter).typeReference
  val entries = destructuring.entries.map {
    it.node
      .text
      .collapseWhitespace()
  }
  val childCount = when (type) {
    null -> 1
    else -> 3
  }
  val supported = destructuring.isParenthesizedNames &&
      destructuring
        .node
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
      else -> concat(text(": "), typeReference(type.node))
    }
  )
}

internal fun DocBuilder.trailingLambda(
  node: ASTNode,
  breakWith: GroupId?,
  measuredWith: GroupId? = null,
  id: GroupId? = null
): Doc = supportedOr({ verbatim(node) }) {
  when (node.psi) {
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
  node: ASTNode,
  breakWith: GroupId? = null,
  measuredWith: GroupId? = null,
  id: GroupId? = null
): Doc {
  val children = node.significantChildren()
  if (children.size != 2 || children[0].psi !is KtContainerNode) {
    throw Unsupported()
  }
  if (children[1].psi is KtLoopExpression) {
    return concat(text("${children[0].text} "), element(children[1]))
  }
  if (children[1].psi !is KtLambdaExpression) throw Unsupported()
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

internal fun DocBuilder.lambdaHead(node: ASTNode): Doc {
  val parameters = (node.psi as KtLambdaExpression).functionLiteral.valueParameterList ?: return text("{")
  return concat(
    text("{ "),
    lambdaParameters(parameters.node),
    text(" ->")
  )
}

/**
 * With [breakWith], the body also goes on its own lines when that group, the call's arguments, breaks. A body that is a
 * single `&&` or `||` expression breaks after every operator when the lambda breaks. A body that does work rather than
 * compute a value from the parameters always goes on its own lines, see [isAction].
 */
internal fun DocBuilder.lambda(
  node: ASTNode,
  breakWith: GroupId? = null,
  measuredWith: GroupId? = null,
  groupId: GroupId? = null
): Doc {
  val literal = node
    .significantChildren()
    .singleOrNull { it.psi is KtFunctionLiteral }
    ?: throw Unsupported()
  val children = literal.significantChildren()
  if (
    children.first().elementType != KtTokens.LBRACE ||
    children.last().elementType != KtTokens.RBRACE
  ) {
    throw Unsupported()
  }
  val header = mutableListOf(text("{"))
  var body: ASTNode? = null
  for (child in children.subList(1, children.size - 1)) {
    when {
      child.psi is KtParameterList -> header += concat(text(" "), lambdaParameters(child))
      child.elementType == KtTokens.ARROW -> header += text(" ->")
      child.psi is KtBlockExpression -> body = child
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
    .filter(ASTNode::isComment)
    .forEach {
      header += concat(text(" "), comment(it))
    }
  val id = groupId ?: GroupId()
  val single = bodyChildren
    .drop(opening.size)
    .singleOrNull { !it.isWhitespace && it.textLength > 0 }
  val action = isAction(
    expression = single?.psi as? KtExpression,
    parameters = (literal.psi as KtFunctionLiteral).parameterNames()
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
        bodyChildren.any(ASTNode::endsWithLineComment) ||
        bodyChildren
          .firstOrNull { !it.isWhitespace }
          ?.isComment == true,
    id = id,
    breakWith = listOfNotNull(breakWith)
  )
}

/** A `//` comment on the same line as an opening brace, returned with any whitespace before it. */
internal fun openingComment(
  inner: List<ASTNode>
): List<ASTNode> {
  val first = inner.indexOfFirst { !it.isWhitespace }
  val leading = inner.take(first.coerceAtLeast(0))
  return when {
    first < 0 ||
        inner[first].elementType != KtTokens.EOL_COMMENT ||
        leading.any { '\n' in it.text } -> emptyList()
    else -> inner.take(first + 1)
  }
}

internal fun DocBuilder.doubleColon(node: ASTNode): Doc {
  val parts = mutableListOf<Doc>()
  for (child in node.significantChildren()) {
    parts += when {
      child.isComment -> throw Unsupported()
      child.elementType == KtTokens.COLONCOLON -> text("::")
      child.elementType == KtTokens.QUEST ||
          child.elementType == KtTokens.CLASS_KEYWORD -> text(child.text)
      child.psi is KtExpression -> element(child)
      else -> throw Unsupported()
    }
  }
  return Doc.Concat(parts)
}

internal fun DocBuilder.arrayAccess(node: ASTNode): Doc {
  val children = node.significantChildren()
  if (
    children.size != 2 ||
    children[0].psi !is KtExpression ||
    children[1].elementType != KtNodeTypes.INDICES
  ) {
    throw Unsupported()
  }
  return concat(element(children[0]), brackets(children[1]))
}

internal fun DocBuilder.brackets(
  node: ASTNode,
  id: GroupId? = null
): Doc = measured(
  id = null,
  parameters = null,
  build = {
    commaList(
      node = node,
      isItem = { it.psi is KtExpression },
      item = ::element,
      forceBreak = false,
      id = id,
      open = KtTokens.LBRACKET,
      close = KtTokens.RBRACKET
    )
  }
)

internal fun DocBuilder.superExpression(node: ASTNode): Doc = Doc.Concat(
  node.significantChildren()
    .map { child ->
      when {
        child.isComment -> throw Unsupported()
        child.psi is KtTypeReference -> typeReference(child)
        else -> text(child.text)
      }
    }
)

private fun ASTNode.hasSiblingChainOperand(): Boolean {
  var logical: ASTNode? = null
  var parent = treeParent
  while (parent.psi.let { it.isOperatorExpression() || it is KtParenthesizedExpression }) {
    if (parent.isLogical()) logical = parent
    parent = parent.treeParent
  }
  return (logical?.psi as? KtExpression).chainOperandCount() >= 2
}

private fun KtExpression?.chainOperandCount(): Int = when {
  this is KtBinaryExpression && node.isLogical() -> left.chainOperandCount() + right.chainOperandCount()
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

private fun ASTNode.isCondition(): Boolean {
  var current = this
  var parent = treeParent
  while (parent.psi.let { it.isOperatorExpression() || it is KtParenthesizedExpression }) {
    current = parent
    parent = parent.treeParent
  }
  return parent.elementType == KtNodeTypes.CONDITION ||
      parent.psi is KtWhenConditionWithExpression ||
      (parent.psi as? KtWhenExpression)
        ?.subjectExpression
        ?.node == current
}

private fun PsiElement.isOperatorExpression() =
    (this is KtBinaryExpression && operationToken !in KtTokens.ALL_ASSIGNMENTS) ||
    this is KtPrefixExpression ||
    this is KtIsExpression ||
    this is KtBinaryExpressionWithTypeRHS
