package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.FormatConfig
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtBreakExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassInitializer
import org.jetbrains.kotlin.psi.KtCollectionLiteralExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtContinueExpression
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtDoWhileExpression
import org.jetbrains.kotlin.psi.KtDoubleColonExpression
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFileAnnotationList
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtImportList
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtObjectLiteralExpression
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtParameterList
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtScript
import org.jetbrains.kotlin.psi.KtScriptInitializer
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtSuperExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtThrowExpression
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtTypeAlias
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtValueArgumentList
import org.jetbrains.kotlin.psi.KtWhenExpression
import org.jetbrains.kotlin.psi.KtWhileExpression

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
  val parameterGroups = HashMap<ASTNode, GroupId>()
  val argumentGroups = HashMap<ASTNode, GroupId>()
  val brokenSuperTypes = HashMap<ASTNode, GroupId>()
  val headerMarks = HashMap<ASTNode, MarkId>()
  val shortScriptChains = HashSet<ASTNode>()
  val veryShortChains = HashSet<ASTNode>()
  val claimedComments = HashSet<ASTNode>()
  val ifComments = HashMap<ASTNode, Boolean>()
  val tooWide = text(" ".repeat(config.maxLineLength + 1))

  var measuredWith: GroupId? = null
    private set

  var bodyParameters: KtParameterList? = null
    private set

  val bodyParameterGroup: GroupId? get() = bodyParameters
    ?.node
    ?.let(parameterGroups::get)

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
      nodes = file.node.childList(),
      member = ::element,
      blankLineAfter = {
        it.psi is KtFileAnnotationList ||
            it.psi is KtPackageDirective ||
            it.psi is KtImportList
      },
      separateMultilineProperties = true
    )
    return when {
      parts.isEmpty() -> Doc.Concat(parts)
      else -> Doc.Concat(parts + Doc.HardLine)
    }
  }

  fun element(node: ASTNode): Doc = supportedOr({ verbatim(node) }) {
    layout(node)
  }

  fun layout(node: ASTNode): Doc = when (node.psi) {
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
    nodes: List<ASTNode>,
    member: (ASTNode) -> Doc,
    blankLineAfter: (ASTNode) -> Boolean = { false },
    separateMultilineProperties: Boolean = false
  ): List<Doc> {
    val items = ArrayList<ASTNode>(nodes.size)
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
      lineEndsWithComment = node.psi !is KtEnumEntry && node.endsWithLineComment
    }
    return parts
  }

  fun needsBlankLine(
    previous: ASTNode,
    previousDoc: Doc,
    next: ASTNode,
    nextDoc: Doc,
    separateMultilineProperties: Boolean
  ): Boolean {
    val previousPsi = previous.psi
    val nextPsi = next.psi
    if (previousPsi !is KtDeclaration || nextPsi !is KtDeclaration) {
      return false
    }
    if (previousPsi is KtEnumEntry && nextPsi is KtEnumEntry) {
      return false
    }
    return !(previousPsi.isGroupable && nextPsi.isGroupable) ||
        (
          separateMultilineProperties &&
          (previousDoc.containsHardBreak() || nextDoc.containsHardBreak())
        )
  }

  fun KtNamedFunction.parameterGroup() = valueParameterList
    ?.takeIf { it.parameters.isNotEmpty() }
    ?.node
    ?.let(parameterGroups::get)

  fun KtClass.constructorGroup() = primaryConstructor
    ?.valueParameterList
    ?.takeIf { it.parameters.isNotEmpty() }
    ?.node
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

  fun ASTNode.forcesBreak(): Boolean {
    val arguments = significantChildren()
      .mapNotNull { it.psi as? KtValueArgument }
    val named = arguments.filter(KtValueArgument::isNamed)
    val nestedNamed = named.isNotEmpty() &&
        (
          named.any {
            it.getArgumentExpression()
              .hasNamedArgument()
          } ||
          isOnlyNamedArgumentValue()
        )
    return (
          config.namedArgumentsOnSeparateLines &&
          (named.size > 1 || nestedNamed)
        ) ||
        (
          arguments.size > 1 &&
          arguments.any { argument ->
            val value = argument
              .getArgumentExpression()
              ?.node
            value?.isActionLambda() == true || value in veryShortChains
          }
        )
  }

  fun atom(node: ASTNode): Doc = when {
    node.hasWhitespaceInside() -> throw Unsupported()
    else -> text(node.text)
  }

  fun block(node: ASTNode): Doc = braces(
    node = node,
    declarations = false
  )

  fun braces(node: ASTNode, declarations: Boolean): Doc {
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
          when (child.psi) {
            is KtEnumEntry -> listOf(child) +
                child
                  .childList()
                  .let { it.drop(it.enumEntryCodeSize()) }
            else -> listOf(child)
          }
        },
      member = { child ->
        when (child.psi) {
          is KtEnumEntry -> enumEntry(child)
          else -> element(child)
        }
      },
      blankLineAfter = ASTNode::endsEmptyEnumEntries,
      separateMultilineProperties = declarations
    )
    val brace = concat(
      text("{"),
      Doc.Concat(
        opening
          .filter(ASTNode::isComment)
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
  is KtCallExpression -> valueArguments.any { it.isNamed() }
  is KtQualifiedExpression -> selectorExpression.hasNamedArgument()
  else -> false
}

private fun ASTNode.isOnlyNamedArgumentValue(): Boolean {
  val call = treeParent.psi as? KtCallExpression ?: return false
  val qualified = call.parent as? KtQualifiedExpression
  val value = when (call) {
    qualified?.selectorExpression -> qualified
    else -> call
  }
  val argument = value.parent as? KtValueArgument ?: return false
  return argument.isNamed() &&
      (argument.parent as? KtValueArgumentList)
        ?.arguments
        ?.size == 1
}
