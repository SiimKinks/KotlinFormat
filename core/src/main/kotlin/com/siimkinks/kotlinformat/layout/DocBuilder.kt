package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.compactText
import com.siimkinks.kotlinformat.parse.rawStringTrim
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtModifierKeywordToken
import org.jetbrains.kotlin.lexer.KtSingleValueToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtAnnotation
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtAnnotationUseSiteTarget
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBackingField
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtBlockStringTemplateEntry
import org.jetbrains.kotlin.psi.KtBreakExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCatchClause
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtClassInitializer
import org.jetbrains.kotlin.psi.KtCollectionLiteralExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtConstructorCalleeExpression
import org.jetbrains.kotlin.psi.KtConstructorDelegationCall
import org.jetbrains.kotlin.psi.KtConstructorDelegationReferenceExpression
import org.jetbrains.kotlin.psi.KtContainerNode
import org.jetbrains.kotlin.psi.KtContextReceiver
import org.jetbrains.kotlin.psi.KtContextReceiverList
import org.jetbrains.kotlin.psi.KtContinueExpression
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtDoWhileExpression
import org.jetbrains.kotlin.psi.KtDoubleColonExpression
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFileAnnotationList
import org.jetbrains.kotlin.psi.KtFinallySection
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtFunctionType
import org.jetbrains.kotlin.psi.KtFunctionTypeReceiver
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtImportList
import org.jetbrains.kotlin.psi.KtInitializerList
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtLabelReferenceExpression
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtLoopExpression
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtObjectLiteralExpression
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtParameterList
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPostfixExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtPrimaryConstructor
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtPropertyDelegate
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtScript
import org.jetbrains.kotlin.psi.KtScriptInitializer
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtSuperExpression
import org.jetbrains.kotlin.psi.KtSuperTypeList
import org.jetbrains.kotlin.psi.KtSuperTypeListEntry
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtThrowExpression
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtTypeAlias
import org.jetbrains.kotlin.psi.KtTypeArgumentList
import org.jetbrains.kotlin.psi.KtTypeConstraint
import org.jetbrains.kotlin.psi.KtTypeConstraintList
import org.jetbrains.kotlin.psi.KtTypeElement
import org.jetbrains.kotlin.psi.KtTypeParameter
import org.jetbrains.kotlin.psi.KtTypeParameterList
import org.jetbrains.kotlin.psi.KtTypeProjection
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtValueArgumentList
import org.jetbrains.kotlin.psi.KtValueArgumentName
import org.jetbrains.kotlin.psi.KtWhenCondition
import org.jetbrains.kotlin.psi.KtWhenConditionInRange
import org.jetbrains.kotlin.psi.KtWhenConditionIsPattern
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenEntry
import org.jetbrains.kotlin.psi.KtWhenEntryGuard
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
 * Nodes without a layout yet are emitted verbatim, re-indented relative to their original line, with multi-line
 * string literals kept exactly. Each such node is recorded in [fallbacks].
 */
internal class DocBuilder(
  private val config: FormatConfig,
  private val file: KtFile
) {
  private val source = file.text
  private val parameterGroups = HashMap<ASTNode, GroupId>()
  private val brokenSuperTypes = HashMap<ASTNode, GroupId>()
  private val headerMarks = HashMap<ASTNode, MarkId>()
  private val shortScriptChains = HashSet<ASTNode>()
  private var measuredWith: GroupId? = null
  private var bodyParameters: KtParameterList? = null
  private var inTemplate = false
  private val claimedComments = HashSet<ASTNode>()

  val fallbacks: List<Fallback>
    field = mutableListOf()

  val anchoredComments: List<IntRange>
    field = mutableListOf()

  fun build(): Doc {
    val parts = members(
      nodes = file.node.childList(),
      member = ::element,
      blankLineAfter = { it.psi is KtFileAnnotationList || it.psi is KtPackageDirective || it.psi is KtImportList },
      separateMultilineProperties = true
    )
    return when {
      parts.isEmpty() -> Doc.Concat(parts)
      else -> Doc.Concat(parts + Doc.HardLine)
    }
  }

  private fun element(node: ASTNode): Doc = try {
    layout(node)
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun layout(node: ASTNode): Doc = when (node.psi) {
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
    is KtClass, is KtObjectDeclaration, is KtNamedFunction, is KtProperty, is KtClassInitializer,
    is KtSecondaryConstructor, is KtTypeAlias, is KtDestructuringDeclaration -> declaration(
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
    is KtReturnExpression, is KtThrowExpression, is KtBreakExpression, is KtContinueExpression -> jump(node)
    is KtParenthesizedExpression -> parenthesized(node)
    is KtNameReferenceExpression, is KtConstantExpression, is KtThisExpression -> atom(node)
    is KtSuperExpression -> superExpression(node)
    is KtStringTemplateExpression -> string(node)
    is KtDoubleColonExpression -> doubleColon(node)
    is KtPrefixExpression -> prefix(node)
    is KtPostfixExpression -> postfix(node)
    is KtArrayAccessExpression -> arrayAccess(node)
    is KtCollectionLiteralExpression -> brackets(node)
    is KtBinaryExpressionWithTypeRHS, is KtIsExpression -> typeCheck(node)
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
   * Lays out a sequence of members or statements, one per line. A blank line is kept where the input had one and
   * added between declarations unless both are properties or enum entries; with [separateMultilineProperties], also
   * around properties that span lines. Comments directly above a declaration stay attached to it.
   */
  private fun members(
    nodes: List<ASTNode>,
    member: (ASTNode) -> Doc,
    blankLineAfter: (ASTNode) -> Boolean = { false },
    separateMultilineProperties: Boolean = false
  ): List<Doc> {
    val items = mutableListOf<ASTNode>()
    val newlinesBefore = mutableListOf<Int>()
    var newlines = 0
    for (node in nodes) {
      when {
        node.isWhitespace -> newlines += node.text.count { it == '\n' }
        node.textLength > 0 -> {
          items += node
          newlinesBefore += newlines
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
      val sameLine = lineStart >= 0 && !lineEndsWithComment && newlinesBefore[index] == 0
      when {
        sameLine && (node.elementType == KtTokens.SEMICOLON || node.isComment) -> {
          if (node.isComment) parts += text(" ")
          parts += docs[index]
        }
        else -> {
          if (lineStart >= 0) {
            val next = (index until items.size).firstOrNull { !items[it].isComment }
            val blank = blankLineAfter(items[lineStart]) || newlinesBefore[index] >= 2 ||
              next != null && needsBlankLine(
                previous = items[lineStart],
                previousDoc = docs[lineStart],
                next = items[next],
                nextDoc = docs[next],
                separateMultilineProperties = separateMultilineProperties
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

  private fun needsBlankLine(
    previous: ASTNode,
    previousDoc: Doc,
    next: ASTNode,
    nextDoc: Doc,
    separateMultilineProperties: Boolean
  ): Boolean {
    val previousPsi = previous.psi
    val nextPsi = next.psi
    if (previousPsi !is KtDeclaration || nextPsi !is KtDeclaration) return false
    if (previousPsi is KtEnumEntry && nextPsi is KtEnumEntry) return false
    return !(previousPsi.isGroupable && nextPsi.isGroupable) ||
      separateMultilineProperties && (previousDoc.containsHardBreak() || nextDoc.containsHardBreak())
  }

  private val KtDeclaration.isGroupable
    get() = this is KtProperty || this is KtDestructuringDeclaration || this is KtTypeAlias

  private fun declaration(
    node: ASTNode,
    annotationsOnOwnLine: Boolean,
    children: List<ASTNode> = node.childList()
  ): Doc {
    val significant = children.filterNot { it.isWhitespace || it.textLength == 0 }
    val leading = significant.takeWhile(ASTNode::isComment)
    val trailing = significant
      .drop(leading.size)
      .takeLastWhile(ASTNode::isComment)
    val core = significant.subList(leading.size, significant.size - trailing.size)
    val endsWithAnnotation = core
      .firstOrNull { it.psi is KtModifierList }
      ?.significantChildren()
      ?.lastOrNull { !it.isComment }
      ?.psi
      .let { it is KtAnnotationEntry || it is KtAnnotation }
    val afterModifiers = core
      .dropWhile { it.psi !is KtModifierList }
      .drop(1)
      .takeWhile { it.isComment && (endsWithAnnotation || !it.isInlineComment) }
      .takeIf { annotationsOnOwnLine }
      .orEmpty()
    val placed = core.filter { it.isComment && (it.precedesAccessor() || it.followsEquals()) }
    if (core.isEmpty() || core.any { it.isComment && !it.isInlineComment && it !in afterModifiers && it !in placed }) {
      throw Unsupported()
    }

    val header = Header()
    val headerNodes = core - afterModifiers.toSet()
    val mark = headerNodes
      .indexOfFirst { it.psi !is KtModifierList }
      .takeIf { core.any { it.psi is KtTypeConstraintList } }
    headerNodes.forEachIndexed { index, child ->
      if (index == mark) header.parts += Doc.Mark(headerMarks.getOrPut(node, ::MarkId))
      header.emit(
        node = child,
        previous = headerNodes.getOrNull(index - 1),
        annotationsOnOwnLine = annotationsOnOwnLine,
        afterModifiers = afterModifiers
      )
    }
    val parts = mutableListOf<Doc>()
    leading.forEach { comment ->
      val inline = comment.elementType == KtTokens.BLOCK_COMMENT && '\n' !in comment.text &&
        !comment.hasLineBreakAfter
      val separator = when {
        inline && !annotationsOnOwnLine -> text(" ")
        else -> Doc.HardLine
      }
      parts += concat(comment(comment), separator)
    }
    parts += header.parts
    trailing.filterNot(claimedComments::contains).forEach { comment ->
      val separator = when {
        comment.hasLineBreakBefore -> Doc.HardLine
        else -> text(" ")
      }
      parts += concat(separator, comment(comment))
    }
    return Doc.Concat(parts)
  }

  private fun Header.emit(
    node: ASTNode,
    previous: ASTNode?,
    annotationsOnOwnLine: Boolean,
    afterModifiers: List<ASTNode>
  ) {
    val type = node.elementType
    when (val psi = node.psi) {
      is PsiComment -> when {
        node.hasLineBreakBefore && node.followsEquals() -> line(
          indent(
            config.continuationIndent,
            Doc.HardLine,
            comment(node)
          ),
          node
        )
        node.hasLineBreakBefore && node.precedesAccessor() -> line(
          indent(
            config.indent,
            Doc.HardLine,
            comment(node)
          ),
          node
        )
        else -> word(comment(node), node)
      }
      is KtModifierList -> prefix(
        modifiers(
          node = node,
          annotationsOnOwnLine = annotationsOnOwnLine,
          afterModifiers = afterModifiers
        )
      )
      is KtTypeParameterList -> when (previous?.elementType) {
        KtTokens.IDENTIFIER -> attach(typeParameters(node), node)
        else -> word(typeParameters(node), node)
      }
      is KtParameterList -> attach(parameters(node), node)
      is KtInitializerList -> attach(enumEntryArguments(node), node)
      is KtPrimaryConstructor -> when (node.firstChildNode?.psi) {
        is KtParameterList -> attach(parameters(node.firstChildNode), node)
        else -> word(
          declaration(
            node = node,
            annotationsOnOwnLine = false
          ),
          node
        )
      }
      is KtSuperTypeList -> when (psi.parent.parent) {
        is KtObjectLiteralExpression -> attach(superTypes(node), node)
        else -> word(superTypes(node), node)
      }
      is KtClassBody -> word(classBody(node), node)
      is KtBlockExpression -> when (val function = psi.parent) {
        is KtNamedFunction -> word(
          concat(
            firstLineMeasured(
              firstLine = text("{"),
              parameters = function.valueParameterList?.takeIf { it.parameters.isNotEmpty() }
            ),
            block(node)
          ),
          node
        )
        else -> word(block(node), node)
      }
      is KtPropertyAccessor -> when {
        node.isInlineGetter() -> line(inlineGetter(node), node)
        else -> line(
          indent(
            config.indent,
            Doc.HardLine,
            accessor(node)
          ),
          node
        )
      }
      is KtBackingField -> line(
        indent(
          config.indent,
          Doc.HardLine,
          accessor(node)
        ),
        node
      )
      is KtPropertyDelegate -> word(
        delegate(node),
        node
      )
      is KtTypeReference -> when {
        psi.parent is KtTypeAlias && psi.typeElement.let { it is KtFunctionType && it.parameters.isNotEmpty() } -> word(
          typeReference(node),
          node
        )
        psi.parent is KtTypeAlias -> attach(
          group(
            indent(
              config.continuationIndent,
              line,
              typeReference(node)
            )
          ),
          node
        )
        else -> word(returnType(node) ?: typeReference(node), node)
      }
      is KtTypeConstraintList -> word(typeConstraints(node), node)
      is KtConstructorDelegationCall -> word(
        delegationCall(node),
        node
      )
      is KtDestructuringDeclarationEntry -> Unit
      else -> when {
        psi.parent is KtDestructuringDeclaration && type == KtTokens.LPAR -> word(destructuringEntries(node.treeParent), node)
        psi.parent is KtDestructuringDeclaration && (type == KtTokens.COMMA || type == KtTokens.RPAR) -> Unit
        type == KtTokens.DOT -> dot()
        type == KtTokens.LPAR || type == KtTokens.RPAR -> attach(text(node.text), node)
        type == KtTokens.COLON -> when (node.nextCode()?.psi) {
          is KtSuperTypeList, is KtConstructorDelegationCall -> word(text(":"), node)
          else -> attach(text(":"), node)
        }
        previous?.isInlineComment == true && psi is KtExpression && node.followsEquals() -> attach(initializer(node), node)
        previous?.isComment == true && psi is KtExpression && node.followsEquals() -> line(
          indent(
            config.continuationIndent,
            Doc.HardLine,
            measured(
              id = null,
              parameters = null,
              build = { element(node) }
            )
          ),
          node
        )
        previous?.elementType == KtTokens.EQ && psi is KtExpression -> when (psi.parent) {
          is KtParameter -> word(element(node), node)
          is KtNamedFunction -> attach(
            measured(
              id = null,
              parameters = (psi.parent as KtNamedFunction).valueParameterList?.takeIf { it.parameters.isNotEmpty() },
              build = {
                when {
                  psi is KtWhenExpression -> concat(
                    firstLineMeasured(
                      firstLine = concat(
                        text(" "),
                        whenHeader(psi),
                        text(" {")
                      ),
                      parameters = bodyParameters
                    ),
                    initializer(node)
                  )
                  psi is KtTryExpression -> concat(
                    firstLineMeasured(
                      firstLine = text(" try {"),
                      parameters = bodyParameters
                    ),
                    initializer(node)
                  )
                  psi is KtIfExpression -> ifBodyMeasured(
                    node = node,
                    doc = initializer(node)
                  )
                  psi is KtBinaryExpression && !node.isAssignment() -> operatorBodyMeasured(
                    when {
                      node.isLogical() -> try {
                        concat(
                          text(" "),
                          logical(
                            node = node,
                            breaksWith = bodyParameters?.node?.let(parameterGroups::get)
                          )
                        )
                      } catch (_: Unsupported) {
                        initializer(node)
                      }
                      else -> initializer(node)
                    }
                  )
                  node.unwrappedBody() != null -> wrappedBody(node)
                  else -> initializer(node)
                }
              }
            ),
            node
          )
          else -> attach(initializer(node), node)
        }
        type == KtTokens.WHERE_KEYWORD -> line(
          Doc.Group(
            doc = indent(
              config.continuationIndent,
              when (val parameters = (psi.parent as? KtNamedFunction)?.parameterGroup()) {
                null -> line
                else -> Doc.IfGroupBreaks(
                  id = parameters,
                  breakDoc = line,
                  flatDoc = line,
                  undecidedDoc = text(" ")
                )
              },
              text("where")
            ),
            breakWith = listOfNotNull(brokenSuperTypes[node.treeParent]),
            alignedOnBreak = config.continuationIndent + "where ".length
          ),
          node
        )
        type == KtTokens.IDENTIFIER || type == KtTokens.EQ || type is KtKeywordToken -> word(text(node.text), node)
        else -> throw Unsupported()
      }
    }
  }

  private fun accessor(node: ASTNode): Doc = try {
    declaration(
      node = node,
      annotationsOnOwnLine = true
    )
  } catch (_: Unsupported) {
    verbatim(node)
  }

  /**
   * The only accessor of a computed `val`: an expression-body getter with no modifiers. It stays on the property's
   * line when its first line fits there.
   */
  private fun ASTNode.isInlineGetter(): Boolean {
    val getter = psi as KtPropertyAccessor
    val property = getter.parent as? KtProperty ?: return false
    val commented = generateSequence(treePrev, ASTNode::getTreePrev)
      .takeWhile { it.isWhitespace || it.isComment }
      .any(ASTNode::isComment)
    return !commented && getter.isGetter && getter.hasBody() && !getter.hasBlockBody() && getter.modifierList == null &&
      significantChildren().none(ASTNode::isComment) && property.accessors.size == 1 && property.initializer == null && !property.hasDelegate() &&
      property.fieldDeclaration == null
  }

  private fun inlineGetter(node: ASTNode): Doc {
    val getter = accessor(node)
    val id = GroupId()
    return concat(
      Doc.Group(
        doc = indent(
          config.indent,
          line
        ),
        id = id
      ),
      Doc.IfGroupBreaks(
        id = id,
        breakDoc = indent(
          config.indent,
          getter
        ),
        flatDoc = getter
      )
    )
  }

  private fun modifiers(
    node: ASTNode,
    annotationsOnOwnLine: Boolean,
    afterModifiers: List<ASTNode> = emptyList()
  ): Doc = modifierParts(
    children = node.childList() + afterModifiers,
    annotationsOnOwnLine = annotationsOnOwnLine
  )

  private fun annotated(node: ASTNode, lambdaId: GroupId? = null): Doc {
    val children = node.childList()
    val base = children.lastOrNull { !it.isWhitespace && it.textLength > 0 } ?: throw Unsupported()
    if (base.psi !is KtExpression || base.psi is KtAnnotatedExpression) throw Unsupported()
    val annotations = children.subList(0, children.indexOf(base))
    val ownLine = node.treeParent.psi is KtBlockExpression || node.treeParent.psi is KtScriptInitializer ||
      node.startsInitializer()
    return concat(
      modifierParts(
        children = annotations,
        annotationsOnOwnLine = ownLine
      ),
      when (lambdaId) {
        null -> element(base)
        else -> trailingLambda(
          node = base,
          breakWith = null,
          id = lambdaId
        )
      }
    )
  }

  private fun modifierParts(children: List<ASTNode>, annotationsOnOwnLine: Boolean): Doc {
    val parts = mutableListOf<Doc>()
    var lastAnnotation: PsiElement? = null
    for (child in children) {
      when {
        child.isWhitespace || child.textLength == 0 -> Unit
        child.isComment && !annotationsOnOwnLine -> throw Unsupported()
        child.isComment -> {
          val endsLine = child.elementType == KtTokens.EOL_COMMENT || child.hasLineBreakAfter
          val attached = !child.hasLineBreakBefore && endsLine && parts.lastOrNull() == Doc.HardLine
          if (attached) parts.removeLast()
          val annotation = parts.lastOrNull()?.takeIf { attached && lastAnnotation is KtAnnotationEntry }
          parts += when {
            !attached -> comment(child)
            child.elementType == KtTokens.EOL_COMMENT && annotation?.containsHardBreak() == false -> {
              parts.removeLast()
              trailingAnnotationComment(
                annotation = annotation,
                comment = comment(child)
              )
            }
            else -> concat(text(" "), comment(child))
          }
          parts += Doc.HardLine
        }
        child.elementType is KtModifierKeywordToken -> parts += text("${child.text} ")
        child.psi is KtContextReceiverList -> {
          parts += contextParameters(child)
          parts += when {
            annotationsOnOwnLine -> Doc.HardLine
            else -> text(" ")
          }
        }
        else -> {
          lastAnnotation = child.psi
          parts += annotation(child)
          parts += when {
            annotationsOnOwnLine -> Doc.HardLine
            else -> text(" ")
          }
        }
      }
    }
    return Doc.Concat(parts)
  }

  private fun contextParameters(node: ASTNode, lastResort: Boolean = false): Doc = commaList(
    node = node,
    isItem = { it.psi is KtParameter || it.psi is KtContextReceiver },
    item = { item ->
      when (item.psi) {
        is KtParameter -> parameter(item)
        else -> contextReceiver(item)
      }
    },
    forceBreak = false,
    id = null,
    lastResort = lastResort,
    keyword = KtTokens.CONTEXT_KEYWORD
  )

  private fun contextReceiver(node: ASTNode): Doc = try {
    val parts = mutableListOf<Doc>()
    for (child in node.significantChildren()) {
      parts += when {
        child.psi is KtTypeReference -> typeReference(child)
        child.elementType == KtNodeTypes.LABEL_QUALIFIER && child.comments().isEmpty() -> text(child.compactText())
        else -> throw Unsupported()
      }
    }
    Doc.Concat(parts)
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun trailingAnnotationComment(annotation: Doc, comment: Doc): Doc {
    val onSameLine = concat(
      annotation,
      text(" "),
      comment
    )
    return Doc.IfFits(
      measure = onSameLine,
      flatDoc = onSameLine,
      breakDoc = concat(
        comment,
        Doc.HardLine,
        annotation
      )
    )
  }

  private fun delegate(node: ASTNode): Doc {
    val children = node.significantChildren()
    if (children.size != 2 || children[0].elementType != KtTokens.BY_KEYWORD || children[1].psi !is KtExpression) {
      return verbatim(node)
    }
    return concat(text("by"), initializer(children[1]))
  }

  private fun initializer(node: ASTNode): Doc {
    val first = node.leftmostOperand()
    if (first.psi is KtAnnotatedExpression && first.startsInitializer()) {
      return indent(
        config.continuationIndent,
        Doc.HardLine,
        measured(
          id = null,
          parameters = null,
          build = { element(node) }
        )
      )
    }
    val expression = element(node)
    val parent = node.treeParent.psi
    val declaration = parent is KtProperty || parent is KtBackingField || parent is KtDestructuringDeclaration ||
      parent is KtNamedFunction
    return when {
      declaration && (node.psi is KtCallExpression || node.psi is KtLambdaExpression) -> Doc.IfFits(
        measure = concat(
          text(" "),
          when (node.psi) {
            is KtLambdaExpression -> lambdaHead(node)
            else -> callHead(node)
          }
        ),
        flatDoc = concat(text(" "), expression),
        breakDoc = indent(
          config.continuationIndent,
          Doc.HardLine,
          expression
        ),
        lastResort = true
      )
      node.psi is KtCallExpression || node.psi is KtQualifiedExpression || node.psi is KtLambdaExpression ||
        node.psi is KtIfExpression || node.psi is KtTryExpression || node.isElvis() || node.isLogical() ||
        node.precedence() != null || expression.containsHardBreak() -> concat(
        text(" "),
        expression
      )
      else -> group(
        indent(
          config.continuationIndent,
          line,
          expression
        )
      )
    }
  }

  private fun wrappedBody(node: ASTNode): Doc {
    val expression = element(node)
    val sameLine = concat(text(" "), expression)
    val wrapped = when {
      expression.containsHardBreak() -> sameLine
      else -> group(
        indent(
          config.continuationIndent,
          line,
          expression
        )
      )
    }
    val id = bodyParameters?.node?.let(parameterGroups::get) ?: return wrapped
    val body = node.unwrappedBody()
    val unwrapped = when (body?.psi) {
      is KtCallExpression -> Doc.IfFits(
        measure = concat(text(" "), callHead(body)),
        flatDoc = sameLine,
        breakDoc = indent(
          config.continuationIndent,
          Doc.HardLine,
          expression
        ),
        lastResort = true
      )
      else -> sameLine
    }
    return Doc.IfGroupBreaks(
      id = id,
      breakDoc = unwrapped,
      flatDoc = wrapped,
      undecidedDoc = unwrapped
    )
  }

  private fun parameters(node: ASTNode): Doc {
    val parameters = node
      .significantChildren()
      .filter { it.psi is KtParameter }
    return commaList(
      node = node,
      isItem = { it.psi is KtParameter },
      item = ::parameter,
      forceBreak = parameters.size >= 2 && parameters.any { (it.psi as KtParameter).declaresSomething() },
      id = parameterGroups.getOrPut(node, ::GroupId)
    )
  }


  /** Whether the parameter has more than a name and a type, which makes a parameter list hard to scan inline. */
  private fun KtParameter.declaresSomething(): Boolean {
    val type = when (val element = typeReference?.typeElement) {
      is KtNullableType -> element.innerType
      else -> element
    }
    return hasDefaultValue() || hasValOrVar() || isVarArg || type is KtFunctionType ||
      modifierList?.annotationEntries.orEmpty().isNotEmpty()
  }

  private fun parameter(node: ASTNode): Doc = try {
    declaration(
      node = node,
      annotationsOnOwnLine = false
    )
  } catch (_: Unsupported) {
    verbatim(node)
  }

  /**
   * With a primary constructor that has parameters, supertypes break exactly when its parameter list breaks.
   * Otherwise they break when they don't fit. A broken list keeps the first supertype on the header line, except in an
   * object literal.
   */
  private fun superTypes(node: ASTNode): Doc {
    val constructorGroup = (node.treeParent.psi as? KtClass)?.constructorGroup()
    val significant = node
      .childList()
      .filterNot(ASTNode::isWhitespace)
    val entries = significant.filter { it.psi is KtSuperTypeListEntry }
    val literal = node.treeParent.treeParent?.psi is KtObjectLiteralExpression
    val code = significant.filterNot(ASTNode::isComment)
    val comments = entries.map { entry ->
      significant
        .subList(0, significant.indexOf(entry))
        .takeLastWhile(ASTNode::isComment)
    }
    val supported = code.size == entries.size * 2 - 1 && code.indices.all { (it % 2 == 0) == (code[it] in entries) } &&
      comments.first().isEmpty() && significant.last() == entries.last() && entries.none(ASTNode::endsWithLineComment)
    if (!supported || literal && comments.any(List<ASTNode>::isNotEmpty)) {
      return when {
        literal -> concat(text(" "), verbatim(node))
        else -> verbatim(node)
      }
    }
    val commented = comments.any(List<ASTNode>::isNotEmpty)
    val items = mutableListOf<Doc>()
    if (literal) items += line
    entries.forEachIndexed { index, entry ->
      if (index > 0) {
        val inline = comments[index].all {
          it.elementType == KtTokens.BLOCK_COMMENT && '\n' !in it.text && !it.hasLineBreakAfter
        }
        val endOfLine = comments[index].takeWhile { !inline && !it.hasLineBreakBefore }
        items += text(",")
        items += Doc.Concat(endOfLine.map { concat(text(" "), comment(it)) })
        items += when {
          commented -> Doc.HardLine
          constructorGroup == null -> line
          else -> Doc.IfGroupBreaks(
            id = constructorGroup,
            breakDoc = Doc.HardLine,
            flatDoc = text(" ")
          )
        }
        items += Doc.Concat(
          (comments[index] - endOfLine.toSet()).map {
            concat(
              comment(it),
              when {
                inline -> text(" ")
                else -> Doc.HardLine
              }
            )
          }
        )
      }
      items += Doc.AtLineIndent(superTypeEntry(entry))
    }
    val id = GroupId()
    if (!literal && entries.size > 1) {
      brokenSuperTypes[node.treeParent] = when {
        commented || constructorGroup == null -> id
        else -> constructorGroup
      }
    }
    return Doc.Group(
      doc = indent(
        config.continuationIndent,
        Doc.Concat(items)
      ),
      id = id
    )
  }

  private fun KtNamedFunction.parameterGroup() = valueParameterList
    ?.takeIf { it.parameters.isNotEmpty() }
    ?.node
    ?.let(parameterGroups::get)

  private fun KtClass.constructorGroup() = primaryConstructor
    ?.valueParameterList
    ?.takeIf { it.parameters.isNotEmpty() }
    ?.node
    ?.let(parameterGroups::get)

  private fun returnType(node: ASTNode): Doc? {
    val function = node.treeParent.psi as? KtNamedFunction ?: return null
    if (function.typeReference?.node != node) return null
    val parameters = function.valueParameterList?.node?.let(parameterGroups::get) ?: return null
    val type = typeReference(node)
    return Doc.IfGroupBreaks(
      id = parameters,
      breakDoc = type,
      flatDoc = type.flat()
    )
  }

  private fun typeReference(node: ASTNode): Doc = try {
    typeElement(node)
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun typeElement(node: ASTNode): Doc {
    val parts = mutableListOf<Doc>()
    for (child in node.significantChildren()) {
      val type = child.elementType
      parts += when {
        child.isComment -> throw Unsupported()
        child.psi is KtModifierList -> modifiers(
          node = child,
          annotationsOnOwnLine = false
        )
        child.psi is KtTypeReference -> typeReference(child)
        child.psi is KtTypeElement || child.psi is KtFunctionTypeReceiver -> typeElement(child)
        child.psi is KtTypeArgumentList -> typeArguments(child)
        child.psi is KtContextReceiverList -> concat(
          contextParameters(
            node = child,
            lastResort = true
          ),
          text(" ")
        )
        child.psi is KtParameterList -> commaList(
          node = child,
          isItem = { it.psi is KtParameter },
          item = ::parameter,
          forceBreak = false,
          id = null,
          lastResort = node.psi.parent?.parent is KtFunctionType ||
            PsiTreeUtil.getParentOfType(node.psi, KtSuperTypeListEntry::class.java) != null
        )
        child.psi is KtNameReferenceExpression -> atom(child)
        type == KtTokens.ARROW -> text(" -> ")
        type == KtTokens.AND -> text(" & ")
        type in typePunctuation || type == KtTokens.DYNAMIC_KEYWORD -> text(child.text)
        else -> throw Unsupported()
      }
    }
    return Doc.Concat(parts)
  }

  private fun typeArguments(node: ASTNode): Doc = commaList(
    node = node,
    isItem = { it.psi is KtTypeProjection },
    item = { projection -> typePart(projection) },
    forceBreak = false,
    id = null,
    open = KtTokens.LT,
    close = KtTokens.GT,
    lastResort = true
  )

  private fun typeParameters(node: ASTNode): Doc = commaList(
    node = node,
    isItem = { it.psi is KtTypeParameter },
    item = { parameter -> typePart(parameter) },
    forceBreak = false,
    id = null,
    open = KtTokens.LT,
    close = KtTokens.GT,
    lastResort = true
  )

  private fun typeConstraints(node: ASTNode): Doc = try {
    val children = node.significantChildren()
    val afterComma = children.indices.filter { index ->
      children[index].isComment && children
        .subList(0, index)
        .lastOrNull { !it.isComment }
        ?.elementType == KtTokens.COMMA
    }
    val leading = afterComma.filter { index ->
      children[index].leadsItem && children
        .drop(index + 1)
        .firstOrNull { !it.leadsItem }
        ?.psi is KtTypeConstraint
    }
    val beforeComma = children.indices.filter { children[it].isComment && it !in afterComma }
    if (beforeComma.any { !children[it].isInlineComment }) throw Unsupported()
    val separator = when {
      afterComma.any { it !in leading } -> Doc.HardLine
      else -> Doc.IfBrokenSince(
        id = headerMarks.getOrPut(node.treeParent, ::MarkId),
        breakDoc = Doc.HardLine,
        flatDoc = text(" ")
      )
    }
    val parts = mutableListOf<Doc>()
    var pending: Doc? = null
    children.forEachIndexed { index, child ->
      when {
        child.psi is KtTypeConstraint || index in leading -> {
          pending?.let(parts::add)
          pending = null
          parts += when {
            child.isComment -> concat(comment(child), text(" "))
            else -> typePart(child)
          }
        }
        child.elementType == KtTokens.COMMA -> {
          parts += text(",")
          pending = separator
        }
        index in beforeComma || child.isComment && !child.hasLineBreakBefore -> parts += concat(
          text(" "),
          comment(child)
        )
        child.isComment -> {
          parts += pending ?: Doc.HardLine
          parts += comment(child)
          pending = Doc.HardLine
        }
        else -> throw Unsupported()
      }
    }
    Doc.AtColumn(Doc.Concat(parts))
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun typePart(node: ASTNode): Doc = try {
    val parts = mutableListOf<Doc>()
    for (child in node.significantChildren()) {
      parts += when {
        child.isComment -> throw Unsupported()
        child.psi is KtModifierList -> modifiers(
          node = child,
          annotationsOnOwnLine = false
        )
        child.psi is KtTypeReference -> typeReference(child)
        child.psi is KtNameReferenceExpression -> atom(child)
        child.elementType == KtTokens.IDENTIFIER || child.elementType == KtTokens.MUL -> text(child.text)
        child.elementType == KtTokens.COLON -> text(" : ")
        else -> throw Unsupported()
      }
    }
    Doc.Concat(parts)
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun call(node: ASTNode, argumentsId: GroupId? = null, lambdaId: GroupId? = null): Doc {
    val children = node.significantChildren()
    val id = argumentsId ?: GroupId().takeIf {
      children.any { it.psi is KtLambdaArgument } && children.any { it.psi is KtValueArgumentList }
    }
    val parts = mutableListOf<Doc>()
    for (child in children) {
      parts += when (child.psi) {
        is KtTypeArgumentList -> typeArguments(child)
        is KtValueArgumentList -> bodyMeasured(
          doc = arguments(
            node = child,
            id = id
          ),
          parameters = bodyParameters.takeUnless { child.forcesBreak() },
          opening = "("
        )
        is KtLambdaArgument -> concat(
          text(" "),
          bodyMeasured(
            doc = trailingLambda(
              node = child.significantChildren().single(),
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

  private fun arguments(node: ASTNode, id: GroupId? = null, lastResort: Boolean = false): Doc = measured(
    id = null,
    parameters = null,
    build = {
      commaList(
        node = node,
        isItem = { it.psi is KtValueArgument },
        item = ::argument,
        forceBreak = node.forcesBreak(),
        id = id,
        lastResort = lastResort
      )
    }
  )

  private fun <T> measured(id: GroupId?, parameters: KtParameterList?, build: () -> T): T {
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

  private fun bodyMeasured(
    doc: Doc,
    parameters: KtParameterList?,
    longDoc: Doc = doc.flat(),
    opening: String = ""
  ): Doc {
    val id = parameters?.node?.let(parameterGroups::get) ?: return doc
    return Doc.IfGroupBreaks(
      id = id,
      breakDoc = doc,
      flatDoc = doc,
      undecidedDoc = Doc.IfShortLine(
        maxWidth = SHORT_SIGNATURE - opening.length,
        shortDoc = doc,
        longDoc = longDoc,
        measureExactly = true
      )
    )
  }

  private fun operatorBodyMeasured(doc: Doc): Doc = bodyMeasured(
    doc = doc,
    parameters = bodyParameters,
    longDoc = when {
      doc.containsHardBreak() -> text(" ".repeat(config.maxLineLength + 1))
      else -> doc.flat()
    }
  )

  private fun firstLineMeasured(firstLine: Doc, parameters: KtParameterList?): Doc {
    val id = parameters?.node?.let(parameterGroups::get) ?: return Doc.Concat(emptyList())
    val empty = Doc.Concat(emptyList())
    return Doc.IfGroupBreaks(
      id = id,
      breakDoc = empty,
      flatDoc = empty,
      undecidedDoc = concat(
        firstLine.flat(),
        Doc.IfShortLine(
          maxWidth = SHORT_SIGNATURE,
          shortDoc = Doc.HardLine,
          longDoc = text(" ".repeat(config.maxLineLength + 1)),
          measureExactly = true
        )
      )
    )
  }

  private fun ASTNode.forcesBreak(): Boolean {
    val arguments = significantChildren().mapNotNull { it.psi as? KtValueArgument }
    val named = arguments.count(KtValueArgument::isNamed)
    return config.namedArgumentsOnSeparateLines && named > 1 ||
      arguments.size > 1 && arguments.any { it.getArgumentExpression()?.node?.isActionLambda() == true }
  }

  private fun ASTNode.isLambdaValueArgument(): Boolean {
    val argument = treeParent.psi
    return argument is KtValueArgument && argument !is KtLambdaArgument
  }

  private fun ASTNode.isActionLambda(): Boolean {
    val lambda = psi as? KtLambdaExpression ?: return false
    return isAction(
      expression = lambda.bodyExpression
        ?.statements
        ?.singleOrNull(),
      parameters = lambda.functionLiteral.parameterNames()
    )
  }

  /**
   * `(a, b)` on one line when it fits, otherwise with every item on its own line and `)` on its own line. Comments
   * between items keep their order and placement: an own-line comment stays on its own line, an end-of-line comment
   * stays after its item or comma and breaks the list, and an inline `/* … */` stays attached to the item after it.
   */
  private fun commaList(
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
    if (keyword != null && all.first().elementType != keyword) return verbatim(node)
    val afterKeyword = when (keyword) {
      null -> all
      else -> all.drop(1)
    }
    val leading = afterKeyword.takeWhile { keyword != null && it.isComment }
    val children = afterKeyword.drop(leading.size)
    if (children.firstOrNull()?.elementType != open || children.last().elementType != close) return verbatim(node)
    val inner = children.subList(1, children.size - 1)
    val structure = inner.filterNot(ASTNode::isComment)
    val items = structure.filter(isItem)
    val wellFormed = structure.withIndex().all { (index, child) ->
      when (index % 2) {
        0 -> isItem(child)
        else -> child.elementType == KtTokens.COMMA
      }
    }
    if (!wellFormed) return verbatim(node)
    if (items.isEmpty()) {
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
    fun lineBreak() {
      parts += pendingBreak ?: when {
        needsNewline -> Doc.HardLine
        else -> text("")
      }
      pendingBreak = null
      needsNewline = false
    }
    inner.forEachIndexed { index, child ->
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
          if (inner.drop(index + 1).none(isItem)) return@forEachIndexed
          if (needsNewline) parts += Doc.HardLine
          parts += text(",")
          pendingBreak = line
          needsNewline = false
        }
        child.leadsItem && inner.drop(index + 1).firstOrNull { !it.leadsItem }?.let(isItem) == true -> {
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
          if (child.elementType == KtTokens.EOL_COMMENT || child.hasLineBreakAfter) {
            needsNewline = true
            breaks = true
          }
        }
      }
    }
    if (config.trailingCommas) parts.add(lastItemEnd, Doc.IfBreak(text(",")))
    val group = Doc.Group(
      doc = concat(
        text(open.value),
        indent(
          config.indent,
          Doc.Concat(parts)
        ),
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

  private fun argument(node: ASTNode): Doc = try {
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
  } catch (_: Unsupported) {
    verbatim(node)
  }

  /**
   * A receiver followed by `.` or `?.` selectors. A chain with two or more calls or two or more safe calls puts every
   * link on its own line. A call receiver counts as a call unless a link always breaks, such as a block lambda, and no
   * link is a call with a trailing lambda whose name is longer than [SHORT_LAMBDA_CALL_NAME]. Any other chain does so
   * only when its receiver and selectors, up to each call's `(`, don't fit or when the group [breakWith] breaks. In a
   * script, a chain with two or more calls instead stays on one line when the line up to the chain's end, or up to the
   * `{` of a last lambda that breaks, holds at most [SHORT_SIGNATURE] columns. The first link may stay on a plain name
   * or `this` receiver when the line so far is no wider than the continuation indent. When the receiver is a call whose
   * arguments break, every link starts its own line at the column of its `)`, and when it ends in a `}` on its own
   * line, at the column of that `}`. Also returns the id of that argument list or of the group that decides the `}`.
   */
  private fun chain(node: ASTNode, breakWith: GroupId? = null): Pair<Doc, GroupId?> {
    val links = mutableListOf<Doc>()
    val heads = mutableListOf<Doc>()
    val selectors = mutableListOf<ASTNode>()
    val linkComments = mutableListOf<List<ASTNode>>()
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
        it.elementType == KtTokens.DOT || it.elementType == KtTokens.SAFE_ACCESS
      }
      val supported = operatorIndex >= 1 && operatorIndex == children.size - 2 && !children.first().isComment &&
        !children.last().isComment && children.subList(1, operatorIndex).all(ASTNode::isComment)
      if (!supported) throw Unsupported()
      val nested = children.first()
      val operator = children[operatorIndex]
      val selector = children.last()
      linkComments.add(0, children.subList(1, operatorIndex))
      val selectorDoc = element(selector)
      links.add(0, concat(text(operator.text), selectorDoc, text(suffix)))
      heads.add(
        0,
        concat(
          text(operator.text),
          when (selector.psi) {
            is KtCallExpression -> callHead(selector)
            else -> concat(selectorDoc, text(suffix))
          }
        )
      )
      suffix = ""
      selectors.add(0, selector)
      if (operator.elementType == KtTokens.SAFE_ACCESS) safeCalls++
      receiver = nested
    }
    val (plainReceiver, receiverArguments, receiverBrace) = head(receiver)
    val hasComments = linkComments.any(List<ASTNode>::isNotEmpty)
    val leading = linkComments.map { mutableListOf<Doc>() }
    val trailing = (0..links.size).map { mutableListOf<Doc>() }
    linkComments.forEachIndexed { index, comments ->
      var ownLine = false
      comments.forEach { comment ->
        if (comment.hasLineBreakBefore) ownLine = true
        when {
          ownLine -> leading[index] += concat(comment(comment), Doc.HardLine)
          else -> trailing[index] += concat(text(" "), comment(comment))
        }
      }
    }
    val receiverDoc = Doc.Concat(listOf(plainReceiver) + trailing[0])
    val commentedLinks = links.mapIndexed { index, link ->
      Doc.Concat(leading[index] + link + trailing[index + 1])
    }
    val simpleReceiver = !hasComments &&
      (receiver.psi is KtNameReferenceExpression || receiver.psi is KtThisExpression)
    val broken = commentedLinks.mapIndexed { index, link ->
      val brokenLink = indent(
        config.indent,
        Doc.HardLine,
        link
      )
      when {
        index == 0 && simpleReceiver -> Doc.IfShortLine(
          maxWidth = config.continuationIndent,
          shortDoc = group(
            indent(
              config.indent,
              softLine,
              link
            )
          ),
          longDoc = brokenLink
        )
        else -> brokenLink
      }
    }
    val receiverCalls = when {
      receiver.psi !is KtCallExpression -> 0
      links.none(Doc::containsHardBreak) || selectors.any(ASTNode::isLongLambdaCall) -> 1
      else -> 0
    }
    val calls = selectors.count { it.psi is KtCallExpression } + receiverCalls
    val breaksByCount = calls >= 2 || safeCalls >= 2
    val shortInScript = breaksByCount && !hasComments && file.isScript() &&
      links.dropLast(1).none(Doc::containsHardBreak)
    if (shortInScript) shortScriptChains += node
    val alwaysBreaks = breaksByCount && !shortInScript && !inTemplate || hasComments
    val measure = when {
      shortInScript -> concat(
        chainFirstLine(
          links = links,
          lastSelector = selectors.last()
        ),
        Doc.IfShortLine(
          maxWidth = SHORT_SIGNATURE,
          shortDoc = Doc.Concat(emptyList()),
          longDoc = text(" ".repeat(config.maxLineLength + 1)),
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
      else -> Doc.IfGroupBreaks(
        id = receiverBrace,
        breakDoc = tail(commentedLinks.map { concat(Doc.HardLine, it) }),
        flatDoc = tail(broken),
        undecidedDoc = tail(broken)
      )
    }
    val spansLines = receiverBrace != null && receiverDoc.containsHardBreak() &&
      (alwaysBreaks || node.bodyOwner()?.psi is KtNamedFunction)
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
    return concat(
      measured,
      receiverDoc,
      alignedAfter(
        arguments = receiverArguments,
        aligned = commentedLinks,
        otherwise = tail
      )
    ) to (receiverArguments ?: receiverBrace.takeIf { alwaysBreaks || breakWith != null })
  }

  private fun braceLineMeasured(receiver: Doc): Doc {
    val empty = Doc.Concat(emptyList())
    val id = bodyParameters?.node?.let(parameterGroups::get) ?: return empty
    return Doc.IfGroupBreaks(
      id = id,
      breakDoc = empty,
      flatDoc = empty,
      undecidedDoc = Doc.ShortFirstLine(
        maxWidth = SHORT_SIGNATURE,
        doc = receiver
      )
    )
  }

  private fun chainBodyMeasured(node: ASTNode, receiver: Doc, measure: Doc): Doc {
    val id = bodyParameters?.node?.let(parameterGroups::get)
    val empty = Doc.Concat(emptyList())
    if (id == null || node.bodyOwner()?.psi !is KtNamedFunction) return empty
    return Doc.IfGroupBreaks(
      id = id,
      breakDoc = empty,
      flatDoc = empty,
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
        flatDoc = empty,
        breakDoc = Doc.IfFits(
          measure = receiver,
          flatDoc = text(" ".repeat(config.maxLineLength + 1)),
          breakDoc = empty
        )
      )
    )
  }

  private fun ASTNode.bodyOwner(): ASTNode? = generateSequence(this) { current ->
    current.treeParent?.takeIf { it.wrappedOperand() == current }
  }
    .last()
    .treeParent

  private fun chainFirstLine(links: List<Doc>, lastSelector: ASTNode): Doc {
    val last = links.last()
    if (!last.containsHardBreak() || lastSelector.psi !is KtCallExpression) return Doc.Concat(links)
    val children = lastSelector.significantChildren()
    val call = children
      .takeWhile { it.psi !is KtLambdaArgument }
      .map { child ->
        when (child.psi) {
          is KtTypeArgumentList -> typeArguments(child)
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
    val operator = lastSelector.treeParent
      .significantChildren()
      .last { it.elementType == KtTokens.DOT || it.elementType == KtTokens.SAFE_ACCESS }
    return Doc.Concat(links.dropLast(1) + text(operator.text) + call + opening)
  }

  /** [aligned], each on its own line at the column of `)`, when the argument list [arguments] breaks. */
  private fun alignedAfter(arguments: GroupId?, aligned: List<Doc>, otherwise: Doc): Doc = when (arguments) {
    null -> otherwise
    else -> Doc.IfGroupBreaks(
      id = arguments,
      breakDoc = Doc.Concat(aligned.map { concat(Doc.HardLine, it) }),
      flatDoc = otherwise,
      undecidedDoc = otherwise
    )
  }

  private data class Head(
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
  private fun head(node: ASTNode): Head {
    if (node.isParenthesizedLogical()) {
      val (doc, id) = parenthesizedLogical(node)
      return Head(
        doc = doc,
        arguments = id
      )
    }
    suffixedHead(node)?.let { return it }
    val last = node
      .significantChildren()
      .last()
      .psi
    val id = GroupId()
    return when {
      node.psi is KtWhenExpression || node.psi is KtTryExpression || node.psi is KtIfExpression ||
        node.psi is KtObjectLiteralExpression -> {
        val doc = element(node)
        when {
          doc.endsWithBraceLine() -> Head(
            doc = concat(
              doc,
              Doc.Group(
                doc = Doc.Concat(emptyList()),
                forceBreak = true,
                id = id
              )
            ),
            brace = id
          )
          else -> Head(doc)
        }
      }
      node.psi is KtLambdaExpression -> try {
        val doc = lambda(
          node = node,
          groupId = id
        )
        Head(
          doc = doc,
          brace = id
        )
      } catch (_: Unsupported) {
        Head(verbatim(node))
      }
      node.psi !is KtCallExpression -> Head(element(node))
      last is KtValueArgumentList -> try {
        val doc = call(
          node = node,
          argumentsId = id
        )
        Head(
          doc = doc,
          arguments = id
        )
      } catch (_: Unsupported) {
        Head(verbatim(node))
      }
      last is KtLambdaArgument -> try {
        val argumentsId = GroupId().takeIf { node.significantChildren().any { it.psi is KtValueArgumentList } }
        val doc = call(
          node = node,
          argumentsId = argumentsId,
          lambdaId = id
        )
        Head(
          doc = doc,
          brace = id
        )
      } catch (_: Unsupported) {
        Head(verbatim(node))
      }
      else -> Head(element(node))
    }
  }

  private fun suffixedHead(node: ASTNode): Head? {
    val children = node.significantChildren()
    if (children.any(ASTNode::isComment)) return null
    val inner = when {
      node.psi is KtPostfixExpression && children.size == 2 && children[1].text == "!!" -> children[0]
      node.psi is KtArrayAccessExpression && children.size == 2 && children[1].elementType == KtNodeTypes.INDICES ->
        children[0]
      node.psi is KtParenthesizedExpression && children.size == 3 && !children[1].isLogical() -> children[1]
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
            val empty = Doc.Concat(emptyList())
            head.copy(
              doc = concat(
                head.doc,
                indices,
                Doc.IfGroupBreaks(
                  id = indicesId,
                  breakDoc = empty,
                  flatDoc = Doc.IfGroupBreaks(
                    id = bracket,
                    breakDoc = Doc.Group(
                      doc = empty,
                      forceBreak = true,
                      id = id
                    ),
                    flatDoc = empty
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

  private fun callHead(node: ASTNode): Doc {
    val children = node.significantChildren()
    val head = children
      .takeWhile { it.psi !is KtValueArgumentList && it.psi !is KtLambdaArgument }
      .map { child ->
        when (child.psi) {
          is KtTypeArgumentList -> typeArguments(child).flat()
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

  /**
   * `a ?: b ?: c`, breaking before every `?:` when it doesn't fit or the first operand spans lines. A first operand
   * that is a chain breaks with it. After a call whose arguments break, every `?:` starts at the column of its `)`, and
   * after a `}` on its own line, at the column of that `}`.
   */
  private fun elvis(node: ASTNode): Doc {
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
      is KtQualifiedExpression -> try {
        chain(
          node = first,
          breakWith = id
        )
      } catch (_: Unsupported) {
        verbatim(first) to null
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
  private fun commentsBefore(comments: List<ASTNode>, separator: Doc): Doc {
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

  private fun ASTNode.isElvis() = (psi as? KtBinaryExpression)?.operationToken == KtTokens.ELVIS

  private fun ASTNode.isAssignment() = (psi as? KtBinaryExpression)?.operationToken in KtTokens.ALL_ASSIGNMENTS

  private fun ASTNode.precedence(): Int? = when ((psi as? KtBinaryExpression)?.operationToken) {
    KtTokens.MUL, KtTokens.DIV, KtTokens.PERC -> 1
    KtTokens.PLUS, KtTokens.MINUS -> ADDITIVE
    KtTokens.RANGE, KtTokens.RANGE_UNTIL -> RANGE
    KtTokens.IDENTIFIER -> 4
    KtTokens.IN_KEYWORD, KtTokens.NOT_IN -> 5
    KtTokens.LT, KtTokens.GT, KtTokens.LTEQ, KtTokens.GTEQ -> 6
    KtTokens.EQEQ, KtTokens.EXCLEQ, KtTokens.EQEQEQ, KtTokens.EXCLEQEQEQ -> 7
    else -> null
  }

  private fun assignment(node: ASTNode): Doc {
    val children = node.significantChildren()
    if (children.size != 3 || children[1].elementType != KtNodeTypes.OPERATION_REFERENCE) throw Unsupported()
    if (children[0].psi !is KtExpression || children[2].psi !is KtExpression) throw Unsupported()
    return concat(
      element(children[0]),
      text(" ${children[1].text}"),
      initializer(children[2])
    )
  }

  private fun operation(node: ASTNode): Doc {
    val level = node.precedence() ?: throw Unsupported()
    val operands = mutableListOf<ASTNode>()
    val operators = mutableListOf<String>()
    val operatorComments = mutableListOf<List<ASTNode>>()
    val commentsBeforeOperator = mutableListOf<List<ASTNode>>()
    fun collect(current: ASTNode) {
      if (current.precedence() != level) {
        operands += current
        return
      }
      val children = current.significantChildren()
      val operator = children.indexOfFirst { it.elementType == KtNodeTypes.OPERATION_REFERENCE }
      val supported = operator >= 1 && children.size >= operator + 2 && !children.first().isComment &&
        !children.last().isComment && children.subList(1, children.size - 1).all { it.isComment || it == children[operator] }
      if (!supported || operator > 1 && level != RANGE) throw Unsupported()
      collect(children.first())
      operators += children[operator].text
      commentsBeforeOperator += listOf(children.subList(1, operator))
      operatorComments += children.subList(operator + 1, children.size - 1)
      operands += children.last()
    }
    collect(node)
    val operationId = GroupId()
    val docs = operands.map {
      when {
        level <= ADDITIVE && (it.psi as? KtQualifiedExpression)?.chainRoot() is KtCallExpression -> try {
          chain(
            node = it,
            breakWith = operationId
          ).first
        } catch (_: Unsupported) {
          verbatim(it)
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

  private fun ASTNode.isLogical() = (psi as? KtBinaryExpression)?.operationToken in logicalOperators

  /**
   * `a && b || c` on one line when it fits, otherwise breaking after every `&&` and `||`, all at one indent. With
   * [breakWith], it also breaks when that group breaks. Operands in parentheses break whenever the chain breaks. A
   * first operand that spans lines is indented one extra level, so its `)` or links sit deeper than the operands that
   * follow. [nested] lays out the inside of such parentheses: operands share the enclosing indent and break with the
   * enclosing group.
   */
  private fun logical(
    node: ASTNode,
    breakWith: GroupId? = null,
    nested: Boolean = false,
    breaksWith: GroupId? = null,
    operandsBreakOnTheirOwn: Boolean = false
  ): Doc {
    val operands = mutableListOf<ASTNode>()
    val operators = mutableListOf<String>()
    val operatorComments = mutableListOf<List<ASTNode>>()
    fun collect(current: ASTNode) {
      if (!current.isLogical()) {
        operands += current
        return
      }
      val children = current.significantChildren()
      val operator = children.indexOfFirst { it.elementType == KtNodeTypes.OPERATION_REFERENCE }
      val supported = operator >= 1 && children.size >= operator + 2 && !children.first().isComment &&
        !children.last().isComment && children.subList(1, children.size - 1).all { it.isComment || it == children[operator] }
      if (!supported) throw Unsupported()
      collect(children.first())
      operators += children[operator].text
      operatorComments += children.subList(1, children.size - 1) - children[operator]
      collect(children.last())
    }
    collect(node)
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

  private fun ASTNode.isParenthesizedLogical(): Boolean {
    val children = significantChildren()
    return psi is KtParenthesizedExpression && children.size == 3 && children[1].isLogical()
  }

  /**
   * `(a && b)` on one line when it fits, otherwise with every operand on its own line inside the parentheses. With
   * [breakWith], it also breaks when that group breaks. Also returns the id of the parentheses' group.
   */
  private fun parenthesizedLogical(node: ASTNode, breakWith: GroupId? = null): Pair<Doc, GroupId> {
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




  private fun destructuringEntries(node: ASTNode): Doc {
    val children = node.significantChildren()
    val open = children.indexOfFirst { it.elementType == KtTokens.LPAR }
    val close = children.indexOfFirst { it.elementType == KtTokens.RPAR }
    val declaration = node.psi as KtDestructuringDeclaration
    val valOrVar = children
      .take(open)
      .any { it.elementType == KtTokens.VAL_KEYWORD || it.elementType == KtTokens.VAR_KEYWORD }
    if (!valOrVar || !declaration.isParenthesizedNames || children.subList(open, close).any(ASTNode::isComment)) {
      throw Unsupported()
    }
    val entries = declaration.entries.map { entry ->
      if (entry.modifierList != null) throw Unsupported()
      val name = text(entry.nameIdentifier?.text ?: throw Unsupported())
      when (val type = entry.typeReference) {
        null -> name
        else -> concat(name, text(": "), typeReference(type.node))
      }
    }
    return concat(
      text("("),
      Doc.Concat(
        entries.flatMapIndexed { index, entry ->
          listOfNotNull(text(", ").takeIf { index > 0 }, entry)
        }
      ),
      text(")")
    )
  }

  private fun lambdaParameters(node: ASTNode): Doc {
    if (node.comments().isNotEmpty()) return verbatim(node)
    val parameters = node
      .significantChildren()
      .filter { it.psi is KtParameter }
    return Doc
      .Concat(
        parameters.flatMapIndexed { index, parameter ->
          listOfNotNull(
            text(", ").takeIf { index > 0 },
            lambdaParameter(parameter)
          )
        }
      )
      .flat()
  }

  private fun lambdaParameter(node: ASTNode): Doc {
    val destructuring = (node.psi as KtParameter).destructuringDeclaration ?: return parameter(node)
    val type = (node.psi as KtParameter).typeReference
    val entries = destructuring.entries.map { it.node.text.collapseWhitespace() }
    val childCount = when (type) {
      null -> 1
      else -> 3
    }
    val supported = destructuring.isParenthesizedNames && destructuring.node.comments().isEmpty() &&
      entries.none { ':' in it } && node.significantChildren().size == childCount
    if (!supported) return verbatim(node)
    return concat(
      text(entries.joinToString(prefix = "(", postfix = ")")),
      when (type) {
        null -> text("")
        else -> concat(text(": "), typeReference(type.node))
      }
    )
  }

  private fun trailingLambda(
    node: ASTNode,
    breakWith: GroupId?,
    measuredWith: GroupId? = null,
    id: GroupId? = null
  ): Doc = try {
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
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun labeled(
    node: ASTNode,
    breakWith: GroupId? = null,
    measuredWith: GroupId? = null,
    id: GroupId? = null
  ): Doc {
    val children = node.significantChildren()
    if (children.size != 2 || children[0].psi !is KtContainerNode) throw Unsupported()
    if (children[1].psi is KtLoopExpression) {
      return concat(
        text("${children[0].text} "),
        element(children[1])
      )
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

  /**
   * With [breakWith], the body also goes on its own lines when that group, the call's arguments, breaks. A body that
   * is a single `&&` or `||` expression breaks after every operator when the lambda breaks. A body that does work
   * rather than compute a value from the parameters always goes on its own lines, see [isAction].
   */
  private fun lambdaHead(node: ASTNode): Doc {
    val parameters = (node.psi as KtLambdaExpression).functionLiteral.valueParameterList ?: return text("{")
    return concat(text("{ "), lambdaParameters(parameters.node), text(" ->"))
  }

  private fun lambda(
    node: ASTNode,
    breakWith: GroupId? = null,
    measuredWith: GroupId? = null,
    groupId: GroupId? = null
  ): Doc {
    val literal = node.significantChildren().singleOrNull { it.psi is KtFunctionLiteral } ?: throw Unsupported()
    val children = literal.significantChildren()
    if (children.first().elementType != KtTokens.LBRACE || children.last().elementType != KtTokens.RBRACE) {
      throw Unsupported()
    }
    val header = mutableListOf<Doc>(text("{"))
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
      .forEach { header += concat(text(" "), comment(it)) }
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
              statement == single && statement.isLogical() -> try {
                logical(
                  node = statement,
                  breakWith = id
                )
              } catch (_: Unsupported) {
                verbatim(statement)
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
        undecidedDoc = line.takeIf { single != null && !action && node.isTrailingLambdaOfCallWithOneArgument() }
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
        indent(
          config.indent,
          bodyLine,
          Doc.Concat(statements)
        ),
        bodyLine,
        text("}")
      ),
      forceBreak = action && !node.isLambdaValueArgument() || opening.isNotEmpty() ||
        bodyChildren.any(ASTNode::endsWithLineComment) ||
        bodyChildren.firstOrNull { !it.isWhitespace }?.isComment == true,
      id = id,
      breakWith = listOfNotNull(breakWith)
    )
  }

  /** A `//` comment on the same line as an opening brace, returned with any whitespace before it. */
  private fun openingComment(inner: List<ASTNode>): List<ASTNode> {
    val first = inner.indexOfFirst { !it.isWhitespace }
    val leading = inner.take(first.coerceAtLeast(0))
    return when {
      first < 0 || inner[first].elementType != KtTokens.EOL_COMMENT || leading.any { '\n' in it.text } -> emptyList()
      else -> inner.take(first + 1)
    }
  }

  private fun ifExpression(
    node: ASTNode,
    breakWith: GroupId? = null,
    carried: List<ASTNode> = emptyList(),
    endOfChain: List<ASTNode> = listOfNotNull(node.endOfChainComment())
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
    if (conditionEnd < 0 || thenIndex < 0 || children.take(conditionEnd).any(ASTNode::isComment)) throw Unsupported()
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
      ?.takeIf { beforeElse.isEmpty() && otherwise !is KtIfExpression && it.opensLine() }
    val head = concat(
      text("if "),
      ifCondition(condition.node)
    )
    val id = GroupId()
    val elseLeading = beforeElse + elseComments.filter { it != elseOpening }
    val elseHead = concat(
      text(" else "),
      Doc.Concat(inlineAfterElse.map { concat(comment(it), text(" ")) })
    )
    val elseDoc = when (otherwise) {
      null -> Doc.Concat(emptyList())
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
    if (node.treeParent?.elementType != KtNodeTypes.ELSE) claimedComments += endOfChain
    return Doc.Group(
      doc = concat(
        head,
        text(" "),
        thenDoc,
        elseDoc
      ),
      forceBreak = node.hasIfComments(),
      id = id,
      breakWith = listOfNotNull(breakWith)
    )
  }

  private fun ASTNode.endOfChainComment(): ASTNode? {
    val expression = psi as KtIfExpression
    if (!hasIfComments()) return null
    val last = generateSequence(expression) { it.`else` as? KtIfExpression }.last()
    if ((last.`else` ?: last.then) is KtBlockExpression) return null
    val parent = treeParent.psi
    if (parent is KtBlockExpression && parent.parent is KtWhenEntry) return null
    if (parent !is KtBlockExpression && parent !is KtDeclaration) return null
    return treeNext
      ?.let { next -> if (next.isWhitespace && '\n' !in next.text) next.treeNext else next }
      ?.takeIf { it.elementType == KtTokens.EOL_COMMENT }
  }

  private fun ASTNode.opensLine() = elementType == KtTokens.EOL_COMMENT && !hasLineBreakBefore

  private fun ASTNode.hasIfComments(): Boolean = generateSequence(psi as KtIfExpression) { it.`else` as? KtIfExpression }
    .any { branch -> branch.node.significantChildren().any(ASTNode::isComment) }

  private fun ifBodyMeasured(node: ASTNode, doc: Doc): Doc {
    val id = bodyParameters?.node?.let(parameterGroups::get) ?: return doc
    val expression = node.psi as KtIfExpression
    val firstLine = concat(
      text(" if "),
      ifCondition(expression.condition?.node ?: return doc).flat(),
      text(" {"),
      Doc.IfShortLine(
        maxWidth = SHORT_SIGNATURE,
        shortDoc = Doc.HardLine,
        longDoc = text(" ".repeat(config.maxLineLength + 1)),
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

  private fun whenExpression(node: ASTNode): Doc {
    val expression = node.psi as KtWhenExpression
    val children = node.childList()
    val open = children.indexOfFirst { it.elementType == KtTokens.LBRACE }
    val close = children.indexOfLast { it.elementType == KtTokens.RBRACE }
    if (open < 0 || close < open || children.subList(0, open).any(ASTNode::isComment)) throw Unsupported()
    val inner = children.subList(open + 1, close)
    val opening = openingComment(inner)
    val nodes = inner.drop(opening.size)
    val semicolons = nodes.filter { it.elementType == KtTokens.SEMICOLON }
    if (semicolons.any { it.previousSignificant()?.psi !is KtWhenEntry }) throw Unsupported()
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
          .map { concat(text(" "), comment(it)) }
      ),
      indent(
        config.indent,
        Doc.HardLine,
        Doc.Concat(entries)
      ),
      Doc.HardLine,
      text("}")
    )
  }

  private fun whenHeader(expression: KtWhenExpression): Doc {
    val subject = expression.subjectVariable ?: expression.subjectExpression ?: return text("when")
    return concat(
      text("when ("),
      element(subject.node),
      text(")")
    )
  }

  private fun whenEntry(node: ASTNode): Doc {
    val entry = node.psi as? KtWhenEntry ?: throw Unsupported()
    val body = entry.expression ?: throw Unsupported()
    val children = node.significantChildren()
    val arrow = children.indexOfFirst { it.elementType == KtTokens.ARROW }
    if (arrow < 0 || children.take(arrow).any(ASTNode::isComment)) throw Unsupported()
    val conditions = when {
      entry.isElse -> text("else")
      else -> {
        val parts = Doc.Concat(
          entry.conditions.flatMapIndexed { index, condition ->
            listOfNotNull(
              concat(text(","), line).takeIf { index > 0 },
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
    val guard = entry.guard?.let(::whenGuard) ?: Doc.Concat(emptyList())
    val bodyDoc = when (body) {
      is KtBlockExpression -> block(body.node)
      else -> element(body.node)
    }
    val afterArrow = children.drop(arrow + 1)
    val comments = afterArrow.takeWhile(ASTNode::isComment)
    if (afterArrow.drop(comments.size).any(ASTNode::isComment)) throw Unsupported()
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
      Doc.Concat(sameLine.map { concat(text(" "), comment(it)) }),
      indent(
        config.indent,
        Doc.HardLine,
        Doc.Concat(ownLine.flatMap { listOf(comment(it), Doc.HardLine) }),
        bodyDoc
      )
    )
  }

  private fun whenGuard(guard: KtWhenEntryGuard): Doc {
    if (guard.node.significantChildren().any(ASTNode::isComment)) throw Unsupported()
    val expression = guard.getExpression()?.node ?: throw Unsupported()
    return try {
      if (!expression.isLogical()) throw Unsupported()
      val id = GroupId()
      val operands = logical(
        node = expression,
        breakWith = id,
        nested = true,
        operandsBreakOnTheirOwn = true
      )
      Doc.Group(
        doc = concat(
          text(" if"),
          indent(
            config.continuationIndent,
            line,
            operands
          )
        ),
        forceBreak = expression.logicalOperandCount() > 2 &&
          (operands.flatWidth() ?: Int.MAX_VALUE) > SHORT_WHEN_CONDITION,
        id = id
      )
    } catch (_: Unsupported) {
      concat(
        text(" if "),
        element(expression)
      )
    }
  }

  private fun whenCondition(condition: KtWhenCondition): Doc {
    if (condition.node.significantChildren().any(ASTNode::isComment)) throw Unsupported()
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

  private fun forLoop(node: ASTNode): Doc {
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
        is KtCallExpression -> concat(
          text("("),
          header,
          text(")")
        )
        else -> Doc.Group(
          concat(
            text("("),
            indent(
              config.indent,
              softLine,
              header
            ),
            softLine,
            text(")")
          )
        )
      },
      text(" "),
      loopBody(node)
    )
  }

  private fun whileLoop(node: ASTNode): Doc {
    val loop = node.psi as KtWhileExpression
    val condition = concat(
      text("while "),
      ifCondition(loop.condition?.node ?: throw Unsupported())
    )
    return when {
      loop.body == null && node.significantChildren().none(ASTNode::isComment) -> condition
      else -> concat(
        condition,
        text(" "),
        loopBody(node)
      )
    }
  }

  private fun doWhileLoop(node: ASTNode): Doc {
    val loop = node.psi as KtDoWhileExpression
    return concat(
      text("do "),
      loopBody(node),
      text(" while "),
      ifCondition(loop.condition?.node ?: throw Unsupported())
    )
  }

  private fun loopBody(node: ASTNode): Doc {
    val body = (node.psi as KtLoopExpression).body as? KtBlockExpression ?: throw Unsupported()
    val container = node.findChildByType(KtNodeTypes.BODY) ?: throw Unsupported()
    if ((node.significantChildren() + container.significantChildren()).any(ASTNode::isComment)) throw Unsupported()
    return block(body.node)
  }

  private fun logicalWhenCondition(node: ASTNode): Doc = try {
    val id = GroupId()
    val operands = logical(
      node = node,
      breakWith = id,
      nested = true,
      operandsBreakOnTheirOwn = true
    )
    Doc.Group(
      doc = indent(
        config.continuationIndent,
        operands
      ),
      forceBreak = node.logicalOperandCount() > 2 &&
        (operands.flatWidth() ?: Int.MAX_VALUE) > SHORT_WHEN_CONDITION,
      id = id
    )
  } catch (_: Unsupported) {
    element(node)
  }

  private fun ASTNode.logicalOperandCount(): Int = when {
    isLogical() -> significantChildren().filterNot(ASTNode::isComment).let {
      it.first().logicalOperandCount() + it.last().logicalOperandCount()
    }
    isParenthesizedLogical() -> significantChildren()[1].logicalOperandCount()
    else -> 1
  }

  private fun tryExpression(node: ASTNode): Doc {
    val expression = node.psi as KtTryExpression
    if (node.significantChildren().any(ASTNode::isComment)) throw Unsupported()
    return concat(
      text("try "),
      block(expression.tryBlock.node),
      Doc.Concat(expression.catchClauses.map(::catchClause)),
      expression.finallyBlock?.let(::finallySection) ?: Doc.Concat(emptyList())
    )
  }

  private fun catchClause(clause: KtCatchClause): Doc {
    if (clause.node.significantChildren().any(ASTNode::isComment)) throw Unsupported()
    return concat(
      text(" catch "),
      parameters(clause.parameterList?.node ?: throw Unsupported()),
      text(" "),
      block(clause.catchBody?.node ?: throw Unsupported())
    )
  }

  private fun finallySection(section: KtFinallySection): Doc {
    if (section.node.significantChildren().any(ASTNode::isComment)) throw Unsupported()
    return concat(
      text(" finally "),
      block(section.finalExpression.node)
    )
  }

  private fun KtIfExpression.hasBlockBranch(): Boolean {
    val branches = generateSequence(this) { it.`else` as? KtIfExpression }
      .flatMap { sequenceOf(it.then, it.`else`.takeUnless { branch -> branch is KtIfExpression }) }
    return branches.any { it is KtBlockExpression && it.statements.isNotEmpty() }
  }

  private fun branch(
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
    val doc = element(expression.node)
    return Doc.IfGroupBreaks(
      id = id,
      breakDoc = concat(
        text("{"),
        Doc.Concat(listOfNotNull(opening).map { concat(text(" "), comment(it)) }),
        indent(
          config.indent,
          Doc.HardLine,
          Doc.Concat(leading.map { concat(comment(it), Doc.HardLine) }),
          doc,
          Doc.Concat(trailing.map { concat(text(" "), comment(it)) })
        ),
        Doc.HardLine,
        text("}")
      ),
      flatDoc = doc,
      undecidedDoc = concat(
        Doc.IfBreak(
          concat(
            text("{"),
            Doc.HardLine
          )
        ),
        doc
      )
    )
  }

  private fun ifCondition(node: ASTNode): Doc = when {
    node.psi is KtCallExpression -> concat(
      text("("),
      element(node),
      text(")")
    )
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

  private fun jump(node: ASTNode): Doc {
    val parts = mutableListOf<Doc>()
    for (child in node.significantChildren()) {
      parts += when {
        child.isComment -> throw Unsupported()
        child.elementType is KtKeywordToken -> text(child.text)
        child.psi is KtLabelReferenceExpression || child.elementType == KtNodeTypes.LABEL_QUALIFIER -> text(child.text)
        else -> concat(text(" "), element(child))
      }
    }
    return Doc.Concat(parts)
  }

  private fun parenthesized(node: ASTNode): Doc {
    val children = node.significantChildren()
    if (children.size != 3 || children.any(ASTNode::isComment)) throw Unsupported()
    if (children[1].isLogical()) return parenthesizedLogical(node).first
    return concat(
      text("("),
      element(children[1]),
      text(")")
    )
  }

  private fun annotation(node: ASTNode): Doc = try {
    if (node.psi !is KtAnnotationEntry && node.psi !is KtAnnotation) throw Unsupported()
    val parts = mutableListOf<Doc>()
    var previous: ASTNode? = null
    for (child in node.significantChildren()) {
      if (child.psi is KtAnnotationEntry && previous?.psi is KtAnnotationEntry) parts += text(" ")
      previous = child
      parts += when {
        child.isComment -> throw Unsupported()
        child.elementType == KtTokens.AT -> text("@")
        child.elementType == KtTokens.COLON -> text(":")
        child.elementType == KtTokens.LBRACKET -> text("[")
        child.elementType == KtTokens.RBRACKET -> text("]")
        child.psi is KtAnnotationEntry -> annotation(child)
        child.psi is KtAnnotationUseSiteTarget -> atom(child)
        child.psi is KtConstructorCalleeExpression -> constructorCallee(child)
        child.psi is KtValueArgumentList -> arguments(child)
        else -> throw Unsupported()
      }
    }
    Doc.Concat(parts)
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun constructorCallee(node: ASTNode): Doc {
    val type = node.significantChildren().singleOrNull { it.psi is KtTypeReference } ?: throw Unsupported()
    if (node.significantChildren().size != 1) throw Unsupported()
    return typeReference(type)
  }

  private fun delegationCall(node: ASTNode): Doc = try {
    val parts = mutableListOf<Doc>()
    for (child in node.significantChildren()) {
      parts += when {
        child.isComment -> throw Unsupported()
        child.psi is KtConstructorDelegationReferenceExpression -> text(child.text)
        child.psi is KtValueArgumentList -> arguments(
          node = child,
          lastResort = true
        )
        else -> throw Unsupported()
      }
    }
    Doc.Concat(parts)
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun superTypeEntry(node: ASTNode): Doc = try {
    val parts = mutableListOf<Doc>()
    for (child in node.significantChildren()) {
      parts += when {
        child.isComment -> throw Unsupported()
        child.psi is KtTypeReference -> typeReference(child)
        child.psi is KtConstructorCalleeExpression -> constructorCallee(child)
        child.psi is KtValueArgumentList -> arguments(
          node = child,
          lastResort = true
        )
        child.elementType == KtTokens.BY_KEYWORD -> text(" by ")
        child.psi is KtExpression -> element(child)
        else -> throw Unsupported()
      }
    }
    Doc.Concat(parts)
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun doubleColon(node: ASTNode): Doc {
    val parts = mutableListOf<Doc>()
    for (child in node.significantChildren()) {
      parts += when {
        child.isComment -> throw Unsupported()
        child.elementType == KtTokens.COLONCOLON -> text("::")
        child.elementType == KtTokens.QUEST || child.elementType == KtTokens.CLASS_KEYWORD -> text(child.text)
        child.psi is KtExpression -> element(child)
        else -> throw Unsupported()
      }
    }
    return Doc.Concat(parts)
  }

  private fun ASTNode.assertedOperand(): ASTNode? {
    if (psi !is KtPostfixExpression) return null
    val children = significantChildren()
    return children
      .first()
      .takeIf { children.size == 2 && children[1].text == "!!" && it.psi is KtQualifiedExpression }
  }

  private fun prefix(node: ASTNode): Doc {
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

  private fun postfix(node: ASTNode): Doc {
    val children = node.significantChildren()
    if (children.size != 2 || children[1].elementType != KtNodeTypes.OPERATION_REFERENCE) throw Unsupported()
    if (children[0].psi !is KtExpression) throw Unsupported()
    return concat(
      element(children[0]),
      text(children[1].text)
    )
  }

  private fun arrayAccess(node: ASTNode): Doc {
    val children = node.significantChildren()
    if (children.size != 2 || children[0].psi !is KtExpression || children[1].elementType != KtNodeTypes.INDICES) {
      throw Unsupported()
    }
    return concat(
      element(children[0]),
      brackets(children[1])
    )
  }

  private fun brackets(node: ASTNode, id: GroupId? = null): Doc = measured(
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

  private fun typeCheck(node: ASTNode): Doc {
    val children = node.significantChildren()
    if (children.size != 3 || children[1].elementType != KtNodeTypes.OPERATION_REFERENCE) throw Unsupported()
    if (children[0].psi !is KtExpression || children[2].psi !is KtTypeReference) throw Unsupported()
    return concat(
      element(children[0]),
      text(" ${children[1].text} "),
      typeReference(children[2])
    )
  }

  private fun objectLiteral(node: ASTNode): Doc {
    val declaration = node.significantChildren().singleOrNull { it.psi is KtObjectDeclaration } ?: throw Unsupported()
    if (node.significantChildren().size != 1) throw Unsupported()
    return declaration(
      node = declaration,
      annotationsOnOwnLine = false
    )
  }

  private fun atom(node: ASTNode): Doc = when {
    node.hasWhitespaceInside() -> throw Unsupported()
    else -> text(node.text)
  }

  private fun superExpression(node: ASTNode): Doc = Doc.Concat(
    node.significantChildren().map { child ->
      when {
        child.isComment -> throw Unsupported()
        child.psi is KtTypeReference -> typeReference(child)
        else -> text(child.text)
      }
    }
  )

  private fun string(node: ASTNode): Doc = when {
    node.rawStringTrim() != null -> trimmedRawString(node) ?: plainString(node)
    else -> plainString(node)
  }

  private fun trimmedRawString(node: ASTNode): Doc? {
    val margin = node.rawStringTrim() == "trimMargin"
    val children = node.childList()
    if (children.first().elementType != KtTokens.OPEN_QUOTE || children.last().elementType != KtTokens.CLOSING_QUOTE) {
      return null
    }
    val lines = mutableListOf(mutableListOf<Any>())
    for (child in children.subList(1, children.size - 1)) {
      when {
        child.elementType == KtNodeTypes.LITERAL_STRING_TEMPLATE_ENTRY ->
          child.text.split('\n').forEachIndexed { index, part ->
            if (index > 0) lines += mutableListOf<Any>()
            if (part.isNotEmpty()) lines.last() += part
          }
        !margin || '\n' in child.text -> return null
        else -> lines.last() += child
      }
    }
    fun List<Any>.isBlank() = all { it is String && it.isBlank() }
    if (lines.size < 3 || !lines.first().isBlank() || !lines.last().isBlank()) return null
    val content = lines.subList(1, lines.size - 1)
    val indents = content.map { line ->
      val leading = line.firstOrNull() as? String ?: ""
      val whitespace = leading.takeWhile(Char::isWhitespace)
      if ('\t' in whitespace) return null
      whitespace.length
    }
    val minIndent = content.indices.filterNot { content[it].isBlank() }.minOfOrNull(indents::get) ?: return null
    val docs = content.mapIndexed { index, line ->
      when {
        line.isBlank() && (margin && line.isNotEmpty() || indents[index] > minIndent) -> return null
        line.isBlank() -> Doc.Concat(emptyList())
        else -> {
          val leading = line.first() as? String ?: return null
          if (margin && !leading.trimStart().startsWith("|")) return null
          val text = when {
            margin -> leading.trimStart()
            else -> leading.drop(minIndent)
          }
          Doc.Concat(
            listOf(text(text)) + line.drop(1).map { part ->
              when (val entry = (part as? ASTNode)?.psi) {
                is KtBlockStringTemplateEntry -> templateEntry(entry)
                null -> text(part as String)
                else -> text(entry.text)
              }
            }
          )
        }
      }
    }
    return Doc.AtLineIndent(
      concat(
        text("\"\"\""),
        indent(
          config.indent,
          Doc.Concat(docs.map { concat(Doc.HardLine, it) })
        ),
        Doc.HardLine,
        text("\"\"\"")
      )
    )
  }

  private fun plainString(node: ASTNode): Doc = when {
    PsiTreeUtil.findChildOfType(node.psi, KtBlockStringTemplateEntry::class.java) != null -> Doc.Concat(
      node.childList().map { child ->
        when (val entry = child.psi) {
          is KtBlockStringTemplateEntry -> templateEntry(entry)
          else -> stringPart(child.text)
        }
      }
    )
    else -> stringPart(node.text)
  }

  private fun stringPart(text: String): Doc = when {
    '\n' in text -> Doc.Verbatim(text)
    else -> text(text)
  }

  private fun templateEntry(entry: KtBlockStringTemplateEntry): Doc {
    val expression = entry.expression ?: throw Unsupported()
    if (entry.node.comments().isNotEmpty()) throw Unsupported()
    val outer = inTemplate
    inTemplate = true
    val doc = try {
      element(expression.node).flat()
    } finally {
      inTemplate = outer
    }
    return when (doc.flatWidth()) {
      null -> Doc.AtLineIndent(
        concat(
          text(entry.node.firstChildNode.text),
          indent(
            config.indent,
            Doc.HardLine,
            element(expression.node)
          ),
          Doc.HardLine,
          text("}")
        )
      )
      else -> concat(
        text(entry.node.firstChildNode.text),
        doc,
        text("}")
      )
    }
  }

  private fun classBody(node: ASTNode): Doc = when {
    node.childList().none { it.psi is KtEnumEntry } -> braces(
      node = node,
      declarations = true
    )
    else -> try {
      braces(
        node = node,
        declarations = true
      )
    } catch (_: Unsupported) {
      verbatim(node)
    }
  }

  private fun enumEntry(node: ASTNode): Doc {
    val children = node.childList()
    val code = children.take(children.enumEntryCodeSize())
    val core = code.takeWhile { it.elementType !in enumEntryTerminators }
    val terminators = code.drop(core.size)
    if (terminators.any(ASTNode::isComment) || core.lastOrNull { !it.isWhitespace }?.endsWithLineComment == true) {
      throw Unsupported()
    }
    val isLast = generateSequence(node.treeNext, ASTNode::getTreeNext).none { it.psi is KtEnumEntry }
    val comma = when {
      !isLast || config.trailingCommas -> text(",")
      else -> Doc.Concat(emptyList())
    }
    val semicolon = when {
      terminators.none { it.elementType == KtTokens.SEMICOLON } -> Doc.Concat(emptyList())
      config.trailingCommas -> concat(Doc.HardLine, text(";"))
      else -> text(";")
    }
    return concat(
      declaration(
        node = node,
        annotationsOnOwnLine = true,
        children = core
      ),
      comma,
      semicolon
    )
  }

  private fun enumEntryArguments(node: ASTNode): Doc = arguments(
    node
      .findChildByType(KtNodeTypes.SUPER_TYPE_CALL_ENTRY)
      ?.findChildByType(KtNodeTypes.VALUE_ARGUMENT_LIST)
      ?: throw Unsupported()
  )

  private fun block(node: ASTNode): Doc = braces(
    node = node,
    declarations = false
  )

  private fun braces(node: ASTNode, declarations: Boolean): Doc {
    val children = node.childList()
    if (children.firstOrNull()?.elementType != KtTokens.LBRACE || children.last().elementType != KtTokens.RBRACE) {
      throw Unsupported()
    }
    val inner = children.subList(1, children.size - 1)
    val opening = openingComment(inner)
    val members = members(
      nodes = inner
        .drop(opening.size)
        .flatMap { child ->
          when (child.psi) {
            is KtEnumEntry -> listOf(child) + child.childList().let { it.drop(it.enumEntryCodeSize()) }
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
          .map { concat(text(" "), comment(it)) }
      )
    )
    return when {
      members.isEmpty() && opening.isEmpty() -> text("{}")
      members.isEmpty() -> concat(brace, Doc.HardLine, text("}"))
      else -> concat(
        brace,
        indent(
          config.indent,
          Doc.HardLine,
          Doc.Concat(members)
        ),
        Doc.HardLine,
        text("}")
      )
    }
  }

  private fun script(node: ASTNode): Doc {
    val block = node.childList().singleOrNull { it.psi is KtBlockExpression } ?: throw Unsupported()
    return Doc.Concat(
      members(
        nodes = block.childList(),
        member = ::element
      )
    )
  }

  private fun scriptInitializer(node: ASTNode): Doc = element(
    node.significantChildren().singleOrNull() ?: throw Unsupported()
  )

  private fun imports(node: ASTNode): Doc {
    if (node.comments().isNotEmpty()) return verbatim(node)
    val parts = mutableListOf<Doc>()
    (node.psi as KtImportList).imports.forEachIndexed { index, import ->
      if (index > 0) parts += Doc.HardLine
      parts += text(import.node.compactText())
    }
    return Doc.Concat(parts)
  }

  private fun normalized(node: ASTNode): Doc = when {
    node.comments().isNotEmpty() -> verbatim(node)
    else -> text(node.compactText())
  }

  private fun comment(node: ASTNode): Doc {
    if (node.elementType == KtTokens.DOC_COMMENT && node.startsLine) kdoc(node.text)?.let { return it }
    val text = node.text.trimEnd()
    val lines = text.lines()
    if (lines.size == 1) return text(text)
    val starred = lines
      .drop(1)
      .filter(String::isNotBlank)
      .all { it.trimStart().startsWith("*") }
    val start = node.startOffset
    val lineIndent = indentOfLineAt(start)
    if (!starred) {
      anchoredComments += maxOf(source.lastIndexOf('\n', startIndex = start - 1), 0) until start + text.length
    }
    val parts = mutableListOf<Doc>(text(lines.first().trimEnd()))
    lines
      .drop(1)
      .forEach { line ->
        parts += Doc.HardLine
        val content = when {
          starred -> " ${line.trim()}"
          else -> line
            .drop(minOf(line.indentLength(), lineIndent))
            .trimEnd()
        }
        if (line.isNotBlank()) parts += text(content)
      }
    return Doc.AtLineIndent(Doc.Concat(parts))
  }

  private fun verbatim(node: ASTNode): Doc {
    val start = node.startOffset
    val text = node.text.trimEnd()
    fallbacks += Fallback(
      start = when {
        '\n' in text -> maxOf(source.lastIndexOf('\n', startIndex = start - 1), 0)
        else -> start
      },
      end = start + text.length,
      elementType = node.elementType.toString()
    )
    if ('\n' !in text) return text(text)

    val baseIndent = indentOfLineAt(start)
    val parts = mutableListOf<Doc>()
    var position = 0
    for (range in multilineStrings(node)) {
      parts += reindented(
        code = text.substring(position, range.first),
        baseIndent = baseIndent
      )
      parts += Doc.Verbatim(text.substring(range))
      position = range.last + 1
    }
    parts += reindented(
      code = text.substring(position),
      baseIndent = baseIndent
    )
    return Doc.AtLineIndent(Doc.Concat(parts))
  }

  private fun reindented(code: String, baseIndent: Int): List<Doc> {
    val lines = code.split('\n')
    val parts = mutableListOf<Doc>()
    lines.forEachIndexed { index, line ->
      var content = line
      if (index > 0) {
        parts += Doc.HardLine
        val leading = line.takeWhile { it == ' ' || it == '\t' }.length
        content = line.drop(minOf(leading, baseIndent))
      }
      if (index < lines.lastIndex) content = content.trimEnd()
      if (content.isNotEmpty()) parts += text(content)
    }
    return parts
  }

  private fun multilineStrings(node: ASTNode): List<IntRange> {
    val start = node.startOffset
    val ranges = PsiTreeUtil
      .collectElementsOfType(node.psi, KtStringTemplateExpression::class.java)
      .filter { '\n' in it.text }
      .map { (it.textRange.startOffset - start) until (it.textRange.endOffset - start) }
      .sortedBy(IntRange::first)
    val outermost = mutableListOf<IntRange>()
    for (range in ranges) {
      if (outermost.isEmpty() || range.first > outermost.last().last) outermost += range
    }
    return outermost
  }

  private fun indentOfLineAt(offset: Int): Int {
    val lineStart = source.lastIndexOf('\n', startIndex = offset - 1) + 1
    var end = lineStart
    while (end < source.length && (source[end] == ' ' || source[end] == '\t')) end++
    return end - lineStart
  }

  /** Accumulates a declaration header, inserting single spaces between words and failing on misplaced comments. */
  private class Header {
    val parts = mutableListOf<Doc>()
    private var needsSpace = false
    private var endsWithLineComment = false

    fun word(doc: Doc, node: ASTNode) {
      checkSameLine()
      if (needsSpace) parts += text(" ")
      append(doc, node)
    }

    fun attach(doc: Doc, node: ASTNode) {
      checkSameLine()
      append(doc, node)
    }

    fun line(doc: Doc, node: ASTNode) = append(doc, node)

    fun prefix(doc: Doc) {
      parts += doc
      needsSpace = false
    }

    fun dot() {
      checkSameLine()
      parts += text(".")
      needsSpace = false
    }

    private fun append(doc: Doc, node: ASTNode) {
      parts += doc
      needsSpace = true
      endsWithLineComment = node.endsWithLineComment
    }

    private fun checkSameLine() {
      if (endsWithLineComment) throw Unsupported()
    }
  }

  private class Unsupported : RuntimeException(null, null, false, false)
}

private fun ASTNode.isTrailingLambdaOfCallWithOneArgument(): Boolean {
  val call = generateSequence(treeParent, ASTNode::getTreeParent).first { it.psi is KtCallExpression }
  return (call.psi as KtCallExpression).valueArgumentList?.arguments.orEmpty().size <= 1
}

private fun ASTNode.wrappedOperand(): ASTNode? {
  val children = significantChildren()
  val wraps = when (psi) {
    is KtBinaryExpressionWithTypeRHS -> children.size == 3 && children[1].text in setOf("as", "as?")
    is KtPostfixExpression -> children.size == 2 && children[1].text == "!!"
    else -> false
  }
  return children.first().takeIf { wraps }
}

private fun ASTNode.unwrappedBody(): ASTNode? = generateSequence(wrappedOperand(), ASTNode::wrappedOperand)
  .lastOrNull()
  ?.takeIf { it.psi is KtCallExpression || it.psi is KtQualifiedExpression }

private fun ASTNode.leftmostOperand(): ASTNode = when (psi) {
  is KtBinaryExpression -> significantChildren()
    .first()
    .leftmostOperand()
  else -> this
}

private fun ASTNode.startsInitializer(): Boolean = when (treeParent.psi) {
  is KtBinaryExpression -> treeParent.significantChildren().first() == this && treeParent.startsInitializer()
  is KtNamedFunction, is KtProperty, is KtPropertyAccessor, is KtBackingField, is KtDestructuringDeclaration ->
    generateSequence(treePrev, ASTNode::getTreePrev)
      .firstOrNull { !it.isWhitespace && !it.isComment }
      ?.elementType == KtTokens.EQ
  else -> false
}

private fun ASTNode.childList(): List<ASTNode> = generateSequence(firstChildNode, ASTNode::getTreeNext).toList()

private val ASTNode.isWhitespace get() = elementType == TokenType.WHITE_SPACE

private val enumEntryTerminators = setOf(KtTokens.COMMA, KtTokens.SEMICOLON)

private val fullFormEntryTokens = setOf(KtTokens.VAL_KEYWORD, KtTokens.VAR_KEYWORD, KtTokens.EQ)

private val KtDestructuringDeclaration.isParenthesizedNames
  get() = node.findChildByType(KtTokens.LPAR) != null &&
    entries.none { entry -> entry.node.childList().any { it.elementType in fullFormEntryTokens } }

private fun ASTNode.endsEmptyEnumEntries() = elementType == KtTokens.SEMICOLON &&
  (treeParent.treeParent?.psi as? KtClass)?.isEnum() == true &&
  generateSequence(treePrev, ASTNode::getTreePrev).none { it.psi is KtDeclaration }

private fun List<ASTNode>.enumEntryCodeSize() = indexOfLast { !it.isWhitespace && !it.isComment && it.textLength > 0 } + 1

private fun ASTNode.significantChildren() = childList().filterNot { it.isWhitespace || it.textLength == 0 }

private val ASTNode.isComment get() = psi is PsiComment

private fun ASTNode.precedesAccessor() = nextCode()?.psi.let { it is KtPropertyAccessor || it is KtBackingField }

private fun ASTNode.followsEquals(): Boolean {
  val owner = treeParent.psi
  val declaration = owner is KtNamedFunction || owner is KtProperty || owner is KtPropertyAccessor ||
    owner is KtBackingField || owner is KtDestructuringDeclaration
  val previous = generateSequence(treePrev, ASTNode::getTreePrev).firstOrNull { !it.isWhitespace && !it.isComment }
  return declaration && previous?.elementType == KtTokens.EQ
}

private fun ASTNode.hasWhitespaceInside(): Boolean = childList().any { it.isWhitespace || it.isComment || it.hasWhitespaceInside() }

private fun ASTNode.nextCode() = generateSequence(treeNext, ASTNode::getTreeNext).firstOrNull { !it.isWhitespace && !it.isComment }

private fun ASTNode.nextSignificant() = generateSequence(treeNext, ASTNode::getTreeNext).firstOrNull {
  !it.isWhitespace && it.textLength > 0
}

private fun ASTNode.previousSignificant() = generateSequence(treePrev, ASTNode::getTreePrev).firstOrNull {
  !it.isWhitespace && it.textLength > 0
}

private val ASTNode.hasLineBreakBefore get() = treePrev?.let { it.isWhitespace && '\n' in it.text } == true

private val ASTNode.startsLine
  get() = PsiTreeUtil.prevLeaf(psi).let { it == null || it is PsiWhiteSpace && '\n' in it.text }

private fun String.indentLength() = takeWhile { it == ' ' || it == '\t' }.length

private fun ASTNode.isLongLambdaCall(): Boolean {
  val call = psi as? KtCallExpression ?: return false
  val name = (call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() ?: return false
  return call.lambdaArguments.isNotEmpty() && name.length > SHORT_LAMBDA_CALL_NAME
}

private val typePunctuation = setOf(KtTokens.DOT, KtTokens.LPAR, KtTokens.RPAR, KtTokens.QUEST)

private const val SHORT_SIGNATURE = 65
private const val SHORT_LAMBDA_CALL_NAME = 10
private const val SHORT_WHEN_CONDITION = 25

private fun Doc.endsWithBraceLine() = lastParts()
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

private fun Doc.flatWidth(): Int? = when (this) {
  is Doc.Text -> text.length
  is Doc.Verbatim -> text.length.takeUnless { '\n' in text }
  is Doc.Line -> flat.length
  is Doc.IfBreak, is Doc.Mark -> 0
  Doc.HardLine -> null
  is Doc.Indent -> doc.flatWidth()
  is Doc.AtLineIndent -> doc.flatWidth()
  is Doc.AtColumn -> doc.flatWidth()
  is Doc.Concat -> parts.fold(0 as Int?) { total, part -> total?.let { sum -> part.flatWidth()?.let(sum::plus) } }
  is Doc.IfShortLine -> shortDoc.flatWidth()
  is Doc.ShortFirstLine -> doc.flatWidth()
  is Doc.IfFits -> flatDoc.flatWidth()
  is Doc.IfGroupBreaks -> flatDoc.flatWidth()
  is Doc.IfBrokenSince -> flatDoc.flatWidth()
  is Doc.Group -> doc.flatWidth()
}


private const val ADDITIVE = 2
private const val RANGE = 3

private val ASTNode.hasLineBreakAfter get() = treeNext?.let { it.isWhitespace && '\n' in it.text } == true

/** A `/* … */` comment with code on both sides on the same line. */
private val ASTNode.isInlineComment
  get() = elementType == KtTokens.BLOCK_COMMENT && '\n' !in text && !hasLineBreakBefore && !hasLineBreakAfter

private val ASTNode.leadsItem
  get() = elementType == KtTokens.BLOCK_COMMENT && '\n' !in text && !hasLineBreakAfter

private val ASTNode.endsWithLineComment
  get() = generateSequence(this, ASTNode::getLastChildNode)
    .last()
    .elementType == KtTokens.EOL_COMMENT

private val logicalOperators = setOf(KtTokens.ANDAND, KtTokens.OROR)
