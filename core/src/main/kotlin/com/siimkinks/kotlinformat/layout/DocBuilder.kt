package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtArrayAccessExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpressionWithTypeRHS
import com.siimkinks.kotlinformat.syntax.KtBreakExpression
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtClass
import com.siimkinks.kotlinformat.syntax.KtClassInitializer
import com.siimkinks.kotlinformat.syntax.KtCollectionLiteralExpression
import com.siimkinks.kotlinformat.syntax.KtConstantExpression
import com.siimkinks.kotlinformat.syntax.KtContinueExpression
import com.siimkinks.kotlinformat.syntax.KtDeclaration
import com.siimkinks.kotlinformat.syntax.KtDestructuringDeclaration
import com.siimkinks.kotlinformat.syntax.KtDoWhileExpression
import com.siimkinks.kotlinformat.syntax.KtDoubleColonExpression
import com.siimkinks.kotlinformat.syntax.KtEnumEntry
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtFileAnnotationList
import com.siimkinks.kotlinformat.syntax.KtForExpression
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtImportList
import com.siimkinks.kotlinformat.syntax.KtIsExpression
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.KtLambdaExpression
import com.siimkinks.kotlinformat.syntax.KtNameReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtNamedFunction
import com.siimkinks.kotlinformat.syntax.KtObjectDeclaration
import com.siimkinks.kotlinformat.syntax.KtObjectLiteralExpression
import com.siimkinks.kotlinformat.syntax.KtPackageDirective
import com.siimkinks.kotlinformat.syntax.KtParameterList
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.KtPostfixExpression
import com.siimkinks.kotlinformat.syntax.KtPrefixExpression
import com.siimkinks.kotlinformat.syntax.KtProperty
import com.siimkinks.kotlinformat.syntax.KtQualifiedExpression
import com.siimkinks.kotlinformat.syntax.KtReturnExpression
import com.siimkinks.kotlinformat.syntax.KtScript
import com.siimkinks.kotlinformat.syntax.KtScriptInitializer
import com.siimkinks.kotlinformat.syntax.KtSecondaryConstructor
import com.siimkinks.kotlinformat.syntax.KtStringTemplateExpression
import com.siimkinks.kotlinformat.syntax.KtSuperExpression
import com.siimkinks.kotlinformat.syntax.KtThisExpression
import com.siimkinks.kotlinformat.syntax.KtThrowExpression
import com.siimkinks.kotlinformat.syntax.KtTryExpression
import com.siimkinks.kotlinformat.syntax.KtTypeAlias
import com.siimkinks.kotlinformat.syntax.KtValueArgument
import com.siimkinks.kotlinformat.syntax.KtValueArgumentList
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import com.siimkinks.kotlinformat.syntax.KtWhileExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.children
import com.siimkinks.kotlinformat.syntax.childrenOfType
import org.jetbrains.kotlin.lexer.KtTokens

/**
 * A node emitted verbatim because its layout is not implemented yet. Offsets are in the formatted source. Multi-line
 * nodes are re-indented relative to the line they start on, so their range starts at that line's line break.
 */
internal data class Fallback(
  val start: Int,
  val end: Int,
  val elementType: String
)

/**
 * Converts a syntax tree into a [Doc], ignoring the original whitespace except blank lines (capped at one) and
 * comments.
 *
 * Nodes without a layout yet are emitted verbatim, re-indented relative to their original line, with multi-line string
 * literals kept exactly. Each such node is recorded in [fallbacks].
 */
internal class DocBuilder(
  val config: FormatConfig,
  val file: KtFile
) {
  val source: String = file.text
  val parameterGroups = HashMap<SyntaxNode, GroupId>()
  val argumentGroups = HashMap<SyntaxNode, GroupId>()
  val brokenSuperTypes = HashMap<SyntaxNode, GroupId>()
  val headerMarks = HashMap<SyntaxNode, MarkId>()
  val shortScriptChains = HashSet<SyntaxNode>()
  val veryShortChains = HashSet<SyntaxNode>()
  val claimedComments = HashSet<SyntaxNode>()
  val ifComments = HashMap<SyntaxNode, Boolean>()
  val tooWide = text(" ".repeat(config.maxLineLength + 1))

  var measuredWith: GroupId? = null
    private set

  var bodyParameters: KtParameterList? = null
    private set

  val bodyParameterGroup: GroupId? get() = bodyParameters?.let(parameterGroups::get)

  var inTemplate = false
    private set

  val fallbacks: List<Fallback>
    field = mutableListOf()

  val anchoredComments: List<IntRange>
    field = mutableListOf()

  val braceGroups: List<GroupId>
    field = mutableListOf()

  var hasKDocAfterCode = false

  fun addFallback(fallback: Fallback) {
    fallbacks += fallback
  }

  fun addAnchoredComment(range: IntRange) {
    anchoredComments += range
  }

  fun addBraceGroup(id: GroupId) {
    braceGroups += id
  }

  fun build(): Doc {
    val parts = members(
      nodes = file.childList(),
      member = ::element,
      blankLineAfter = {
        it is KtFileAnnotationList ||
            it is KtPackageDirective ||
            it is KtImportList
      },
      separateMultilineProperties = true
    )
    return when {
      parts.isEmpty() -> Doc.Concat(parts)
      else -> Doc.Concat(parts + Doc.HardLine)
    }
  }

  fun element(node: SyntaxNode): Doc = supportedOr({ verbatim(node) }) {
    layout(node)
  }

  fun layout(node: SyntaxNode): Doc = when (node) {
    is KtFileAnnotationList -> Doc.Concat(
      members(
        nodes = node.childList(),
        member = ::annotation
      )
    )
    is KtPackageDirective -> normalized(node)
    is KtImportList -> imports(node)
    is KtScript -> script(node)
    is KtScriptInitializer -> scriptInitializer(node)
    is KtClass,
    is KtObjectDeclaration,
    is KtNamedFunction,
    is KtProperty,
    is KtClassInitializer,
    is KtSecondaryConstructor,
    is KtTypeAlias,
    is KtDestructuringDeclaration -> declaration(
      node = node,
      annotationsOnOwnLine = true
    )
    is KtCallExpression -> call(node)
    is KtQualifiedExpression -> chain(node).first
    is KtBinaryExpression -> when {
      node.isElvis() -> elvis(node)
      node.isLogical() -> logical(node)
      node.isAssignment() -> assignment(node)
      else -> operation(node)
    }
    is KtLambdaExpression -> lambda(node)
    is KtLabeledExpression -> labeled(node)
    is KtAnnotatedExpression -> annotated(node)
    is KtReturnExpression,
    is KtThrowExpression,
    is KtBreakExpression,
    is KtContinueExpression -> jump(node)
    is KtParenthesizedExpression -> parenthesized(node)
    is KtNameReferenceExpression,
    is KtConstantExpression,
    is KtThisExpression -> atom(node)
    is KtSuperExpression -> superExpression(node)
    is KtStringTemplateExpression -> string(node)
    is KtDoubleColonExpression -> doubleColon(node)
    is KtPrefixExpression -> prefix(node)
    is KtPostfixExpression -> postfix(node)
    is KtArrayAccessExpression -> arrayAccess(node)
    is KtCollectionLiteralExpression -> brackets(node)
    is KtBinaryExpressionWithTypeRHS,
    is KtIsExpression -> typeCheck(node)
    is KtObjectLiteralExpression -> objectLiteral(node)
    is KtIfExpression -> ifExpression(node)
    is KtWhenExpression -> whenExpression(node)
    is KtTryExpression -> tryExpression(node)
    is KtForExpression -> forLoop(node)
    is KtWhileExpression -> whileLoop(node)
    is KtDoWhileExpression -> doWhileLoop(node)
    else -> when (node.elementType) {
      KtTokens.SEMICOLON -> text(";")
      else -> throw Unsupported()
    }
  }

  /**
   * Lays out a sequence of members or statements, one per line. A blank line is kept where the input had one and added
   * between declarations unless both are properties or enum entries; with [separateMultilineProperties], also around
   * properties that span lines. Comments directly above a declaration stay attached to it.
   */
  fun members(
    nodes: List<SyntaxNode>,
    member: (SyntaxNode) -> Doc,
    blankLineAfter: (SyntaxNode) -> Boolean = { false },
    separateMultilineProperties: Boolean = false
  ): List<Doc> {
    val items = ArrayList<SyntaxNode>(nodes.size)
    val newlinesBefore = IntArray(nodes.size)
    var newlines = 0
    for (index in nodes.indices) {
      val node = nodes[index]
      when {
        node.isWhitespace -> newlines += node.text.count { it == '\n' }
        node.textLength > 0 -> {
          newlinesBefore[items.size] = newlines
          items += node
          newlines = 0
        }
      }
    }

    val docs = items.map { node ->
      when {
        node.isComment -> comment(node)
        else -> member(node)
      }
    }

    val parts = mutableListOf<Doc>()
    var lineStart = -1
    var lineEndsWithComment = false
    items.forEachIndexed { index, node ->
      if (node in claimedComments) return@forEachIndexed
      val sameLine = lineStart >= 0 &&
          !lineEndsWithComment &&
          newlinesBefore[index] == 0
      when {
        sameLine &&
            (node.elementType == KtTokens.SEMICOLON || node.isComment) -> {
              if (node.isComment) parts += text(" ")
              parts += docs[index]
            }
        else -> {
          if (lineStart >= 0) {
            val next = (index until items.size).firstOrNull { !items[it].isComment }
            val blank = blankLineAfter(items[lineStart]) ||
                newlinesBefore[index] >= 2 ||
                (
                  next != null &&
                  needsBlankLine(
                    previous = items[lineStart],
                    previousDoc = docs[lineStart],
                    next = items[next],
                    nextDoc = docs[next],
                    separateMultilineProperties = separateMultilineProperties
                  )
                )
            parts += when {
              blank -> blankLine
              else -> Doc.HardLine
            }
          }
          parts += docs[index]
          lineStart = index
        }
      }
      lineEndsWithComment = node !is KtEnumEntry && node.endsWithLineComment
    }
    return parts
  }

  fun needsBlankLine(
    previous: SyntaxNode,
    previousDoc: Doc,
    next: SyntaxNode,
    nextDoc: Doc,
    separateMultilineProperties: Boolean
  ): Boolean {
    if (previous !is KtDeclaration || next !is KtDeclaration) {
      return false
    }
    if (previous is KtEnumEntry && next is KtEnumEntry) {
      return false
    }
    return !(previous.isGroupable && next.isGroupable) ||
        (
          separateMultilineProperties &&
          (previousDoc.containsHardBreak() || nextDoc.containsHardBreak())
        )
  }

  fun KtNamedFunction.parameterGroup() = valueParameterList
    ?.takeIf { it.parameters.isNotEmpty() }
    ?.let(parameterGroups::get)

  fun KtClass.constructorGroup() = primaryConstructor
    ?.valueParameterList
    ?.takeIf { it.parameters.isNotEmpty() }
    ?.let(parameterGroups::get)

  fun <T> measured(
    id: GroupId?,
    parameters: KtParameterList?,
    build: () -> T
  ): T {
    val outerId = measuredWith
    val outerParameters = bodyParameters
    measuredWith = id
    bodyParameters = parameters
    return try {
      build()
    } finally {
      measuredWith = outerId
      bodyParameters = outerParameters
    }
  }

  fun <T> inTemplate(build: () -> T): T {
    val outer = inTemplate
    inTemplate = true
    return try {
      build()
    } finally {
      inTemplate = outer
    }
  }

  fun SyntaxNode.forcesBreak(): Boolean {
    val arguments = childrenOfType<KtValueArgument>()
    val named = arguments.filter(KtValueArgument::isNamed)
    val nestedNamed = named.isNotEmpty() &&
        (named.any { it.argumentExpression.hasNamedArgument() } || isOnlyNamedArgumentValue())
    return (
          config.namedArgumentsOnSeparateLines &&
          (named.size > 1 || nestedNamed)
        ) ||
        (
          arguments.size > 1 &&
          arguments.any { argument ->
            val value = argument.argumentExpression
            value != null &&
                (value.isActionLambda() || value in veryShortChains)
          }
        )
  }

  fun atom(node: SyntaxNode): Doc = when {
    node.hasWhitespaceInside() -> throw Unsupported()
    else -> text(node.text)
  }

  fun block(node: SyntaxNode): Doc = braces(
    node = node,
    declarations = false
  )

  fun braces(node: SyntaxNode, declarations: Boolean): Doc {
    val children = node.childList()
    if (
      children.firstOrNull()?.elementType != KtTokens.LBRACE ||
      children.last().elementType != KtTokens.RBRACE
    ) {
      throw Unsupported()
    }
    val inner = children.subList(1, children.size - 1)
    val opening = openingComment(inner)
    val members = members(
      nodes = inner
        .drop(opening.size)
        .flatMap { child ->
          when (child) {
            is KtEnumEntry -> listOf(child) +
                child
                  .childList()
                  .let { it.drop(it.enumEntryCodeSize()) }
            else -> listOf(child)
          }
        },
      member = { child ->
        when (child) {
          is KtEnumEntry -> enumEntry(child)
          else -> element(child)
        }
      },
      blankLineAfter = SyntaxNode::endsEmptyEnumEntries,
      separateMultilineProperties = declarations
    )
    val brace = concat(
      text("{"),
      Doc.Concat(
        opening
          .filter(SyntaxNode::isComment)
          .map {
            concat(text(" "), comment(it))
          }
      )
    )
    return when {
      members.isEmpty() && opening.isEmpty() -> text("{}")
      members.isEmpty() -> concat(brace, Doc.HardLine, text("}"))
      else -> concat(
        brace,
        indent(config.indent, Doc.HardLine, Doc.Concat(members)),
        Doc.HardLine,
        text("}")
      )
    }
  }
}

internal class Unsupported : RuntimeException(null, null, false, false)

internal inline fun <T> supportedOr(
  fallback: () -> T,
  layout: () -> T
): T = try {
  layout()
} catch (_: Unsupported) {
  fallback()
}

private fun KtExpression?.hasNamedArgument(): Boolean = when (this) {
  is KtCallExpression -> valueArguments.any { it.isNamed }
  is KtQualifiedExpression -> selectorExpression.hasNamedArgument()
  else -> false
}

private fun SyntaxNode.isOnlyNamedArgumentValue(): Boolean {
  val call = parent as? KtCallExpression ?: return false
  val qualified = call.parent as? KtQualifiedExpression
  val value = when (call) {
    qualified?.selectorExpression -> qualified
    else -> call
  }
  val argument = value.parent as? KtValueArgument ?: return false
  return argument.isNamed &&
      (argument.parent as? KtValueArgumentList)
        ?.arguments
        ?.size == 1
}
