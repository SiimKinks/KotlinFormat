package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.compactText
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtModifierKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtAnnotation
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtAnnotationUseSiteTarget
import org.jetbrains.kotlin.psi.KtBackingField
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtConstructorCalleeExpression
import org.jetbrains.kotlin.psi.KtConstructorDelegationCall
import org.jetbrains.kotlin.psi.KtConstructorDelegationReferenceExpression
import org.jetbrains.kotlin.psi.KtContextReceiver
import org.jetbrains.kotlin.psi.KtContextReceiverList
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFunctionType
import org.jetbrains.kotlin.psi.KtFunctionTypeReceiver
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtImportList
import org.jetbrains.kotlin.psi.KtInitializerList
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtObjectLiteralExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtParameterList
import org.jetbrains.kotlin.psi.KtPrimaryConstructor
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtPropertyDelegate
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtScriptInitializer
import org.jetbrains.kotlin.psi.KtSuperTypeCallEntry
import org.jetbrains.kotlin.psi.KtSuperTypeList
import org.jetbrains.kotlin.psi.KtSuperTypeListEntry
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
import org.jetbrains.kotlin.psi.KtValueArgumentList
import org.jetbrains.kotlin.psi.KtWhenExpression

internal val KtDeclaration.isGroupable get() =
    this is KtProperty ||
    this is KtDestructuringDeclaration ||
    this is KtTypeAlias

internal fun DocBuilder.declaration(
  node: ASTNode,
  annotationsOnOwnLine: Boolean,
  children: List<ASTNode> = node.childList()
): Doc {
  val significant = children.filterNot { it.isWhitespace || it.textLength == 0 }
  var coreStart = 0
  while (coreStart < significant.size && significant[coreStart].isComment) {
    coreStart++
  }
  var coreEnd = significant.size
  while (coreEnd > coreStart && significant[coreEnd - 1].isComment) {
    coreEnd--
  }
  val leading = significant.subList(0, coreStart)
  val trailing = significant.subList(coreEnd, significant.size)
  val core = significant.subList(coreStart, coreEnd)
  val endsWithAnnotation = core
    .firstOrNull { it.psi is KtModifierList }
    ?.significantChildren()
    ?.lastOrNull { !it.isComment }
    ?.psi
    .let { it is KtAnnotationEntry || it is KtAnnotation }
  val afterModifiers = when {
    annotationsOnOwnLine -> core
      .dropWhile { it.psi !is KtModifierList }
      .drop(1)
      .takeWhile { it.isComment && (endsWithAnnotation || !it.isInlineComment) }
    else -> emptyList()
  }
  val placed = core.filter { it.isComment && (it.precedesAccessor() || it.followsEquals()) }
  if (
    core.isEmpty() ||
    core.any {
      it.isComment &&
          !it.isInlineComment &&
          it !in afterModifiers &&
          it !in placed
    }
  ) {
    throw Unsupported()
  }

  val header = Header()
  val headerNodes = when {
    afterModifiers.isEmpty() -> core
    else -> core - afterModifiers.toSet()
  }
  val mark = when {
    core.any { it.psi is KtTypeConstraintList } -> headerNodes.indexOfFirst { it.psi !is KtModifierList }
    else -> null
  }
  headerNodes.forEachIndexed { index, child ->
    if (index == mark) {
      header.parts += Doc.Mark(headerMarks.getOrPut(node, ::MarkId))
    }
    emit(
      header = header,
      node = child,
      previous = headerNodes.getOrNull(index - 1),
      annotationsOnOwnLine = annotationsOnOwnLine,
      afterModifiers = afterModifiers
    )
  }
  val parts = mutableListOf<Doc>()
  leading.forEach { comment ->
    val separator = when {
      comment.leadsItem && !annotationsOnOwnLine -> text(" ")
      else -> Doc.HardLine
    }
    parts += concat(comment(comment), separator)
  }
  parts += header.parts
  for (comment in trailing) {
    if (comment in claimedComments) continue
    val separator = when {
      comment.hasLineBreakBefore -> Doc.HardLine
      else -> text(" ")
    }
    parts += concat(separator, comment(comment))
  }
  return Doc.Concat(parts)
}

private fun DocBuilder.emit(
  header: Header,
  node: ASTNode,
  previous: ASTNode?,
  annotationsOnOwnLine: Boolean,
  afterModifiers: List<ASTNode>
): Unit = with(header) {
  val type = node.elementType
  when (val psi = node.psi) {
    is PsiComment -> when {
      node.hasLineBreakBefore && node.followsEquals() -> line(
        indent(config.continuationIndent, Doc.HardLine, comment(node)),
        node
      )
      node.hasLineBreakBefore && node.precedesAccessor() -> line(
        indent(config.indent, Doc.HardLine, comment(node)),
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
      KtTokens.IDENTIFIER -> attach(typeList(node), node)
      else -> word(typeList(node), node)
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
        indent(config.indent, Doc.HardLine, accessor(node)),
        node
      )
    }
    is KtBackingField -> line(
      indent(config.indent, Doc.HardLine, accessor(node)),
      node
    )
    is KtPropertyDelegate -> word(delegate(node), node)
    is KtTypeReference -> when {
      psi.parent is KtTypeAlias &&
          psi.typeElement.let { it is KtFunctionType && it.parameters.isNotEmpty() } -> word(typeReference(node), node)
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
      else -> word(
        returnType(node)
          ?: typeReference(node),
        node
      )
    }
    is KtTypeConstraintList -> word(typeConstraints(node), node)
    is KtConstructorDelegationCall -> word(delegationCall(node), node)
    is KtDestructuringDeclarationEntry -> Unit
    else -> when {
      psi.parent is KtDestructuringDeclaration && type == KtTokens.LPAR -> word(
        destructuringEntries(node.treeParent),
        node
      )
      psi.parent is KtDestructuringDeclaration &&
          (type == KtTokens.COMMA || type == KtTokens.RPAR) -> Unit
      type == KtTokens.DOT -> dot()
      type == KtTokens.LPAR || type == KtTokens.RPAR -> attach(text(node.text), node)
      type == KtTokens.COLON -> when (node.nextCode()?.psi) {
        is KtSuperTypeList,
        is KtConstructorDelegationCall -> word(text(":"), node)
        else -> attach(text(":"), node)
      }
      previous?.isInlineComment == true &&
          psi is KtExpression &&
          node.followsEquals() -> attach(initializer(node), node)
      previous?.isComment == true &&
          psi is KtExpression &&
          node.followsEquals() -> line(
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
              concat(
                signatureMeasured(bodyParameters),
                when {
                  psi is KtWhenExpression -> concat(
                    firstLineMeasured(
                      firstLine = concat(text(" "), whenHeader(psi), text(" {")),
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
                  psi is KtBinaryExpression && node.isLogical() -> supportedOr({ initializer(node) }) {
                    logical(
                      node = node,
                      breaksWith = bodyParameterGroup,
                      afterEquals = true
                    )
                  }
                  node.unwrappedBody() != null -> wrappedBody(node)
                  else -> initializer(node)
                }
              )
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
      type == KtTokens.IDENTIFIER ||
          type == KtTokens.EQ ||
          type is KtKeywordToken -> word(text(node.text), node)
      else -> throw Unsupported()
    }
  }
}

private fun DocBuilder.accessor(node: ASTNode): Doc = supportedOr({ verbatim(node) }) {
  declaration(
    node = node,
    annotationsOnOwnLine = true
  )
}

/**
 * The only accessor of a computed `val`: an expression-body getter with no modifiers. It stays on the property's line
 * when its first line fits there.
 */
private fun ASTNode.isInlineGetter(): Boolean {
  val getter = psi as KtPropertyAccessor
  val property = getter.parent as? KtProperty ?: return false
  val commented = generateSequence(treePrev, ASTNode::getTreePrev)
    .takeWhile { it.isWhitespace || it.isComment }
    .any(ASTNode::isComment)
  return !commented &&
      getter.isGetter &&
      getter.hasBody() &&
      !getter.hasBlockBody() &&
      getter.modifierList == null &&
      significantChildren()
        .none(ASTNode::isComment) &&
      property.accessors.size == 1 &&
      property.initializer == null &&
      !property.hasDelegate() &&
      property.fieldDeclaration == null
}

private fun DocBuilder.inlineGetter(node: ASTNode): Doc {
  val getter = accessor(node)
  val id = GroupId()
  return concat(
    Doc.Group(
      doc = indent(config.indent, line),
      id = id
    ),
    Doc.IfGroupBreaks(
      id = id,
      breakDoc = indent(config.indent, getter),
      flatDoc = getter
    )
  )
}

private fun DocBuilder.modifiers(
  node: ASTNode,
  annotationsOnOwnLine: Boolean,
  afterModifiers: List<ASTNode> = emptyList()
): Doc = modifierParts(
  children = node.childList() + afterModifiers,
  annotationsOnOwnLine = annotationsOnOwnLine
)

internal fun DocBuilder.annotated(
  node: ASTNode,
  lambdaId: GroupId? = null
): Doc {
  val children = node.childList()
  val base = children
    .lastOrNull { !it.isWhitespace && it.textLength > 0 }
    ?: throw Unsupported()
  if (base.psi !is KtExpression || base.psi is KtAnnotatedExpression) {
    throw Unsupported()
  }
  val annotations = children.subList(0, children.indexOf(base))
  val ownLine = node.treeParent.psi is KtBlockExpression ||
      node.treeParent.psi is KtScriptInitializer ||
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

private fun DocBuilder.modifierParts(
  children: List<ASTNode>,
  annotationsOnOwnLine: Boolean
): Doc {
  val parts = mutableListOf<Doc>()
  var lastAnnotation: PsiElement? = null
  for (child in children) {
    when {
      child.isWhitespace || child.textLength == 0 -> Unit
      child.isComment && !annotationsOnOwnLine -> throw Unsupported()
      child.isComment -> {
        val endsLine = child.elementType == KtTokens.EOL_COMMENT ||
            child.hasLineBreakAfter
        val attached = !child.hasLineBreakBefore &&
            endsLine &&
            parts.lastOrNull() == Doc.HardLine
        if (attached) parts.removeLast()
        val annotation = parts
          .lastOrNull()
          ?.takeIf { attached && lastAnnotation is KtAnnotationEntry }
        parts += when {
          !attached -> comment(child)
          child.elementType == KtTokens.EOL_COMMENT &&
              annotation?.containsHardBreak() == false -> {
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

private fun DocBuilder.contextParameters(
  node: ASTNode,
  lastResort: Boolean = false
): Doc = commaList(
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

private fun DocBuilder.contextReceiver(
  node: ASTNode
): Doc = supportedOr({ verbatim(node) }) {
  val parts = mutableListOf<Doc>()
  for (child in node.significantChildren()) {
    parts += when {
      child.psi is KtTypeReference -> typeReference(child)
      child.elementType == KtNodeTypes.LABEL_QUALIFIER &&
          child
            .comments()
            .isEmpty() -> text(child.compactText())
      else -> throw Unsupported()
    }
  }
  Doc.Concat(parts)
}

private fun trailingAnnotationComment(
  annotation: Doc,
  comment: Doc
): Doc {
  val onSameLine = concat(annotation, text(" "), comment)
  return Doc.IfFits(
    measure = onSameLine,
    flatDoc = onSameLine,
    breakDoc = concat(comment, Doc.HardLine, annotation)
  )
}

private fun DocBuilder.delegate(node: ASTNode): Doc {
  val children = node.significantChildren()
  if (
    children.size != 2 ||
    children[0].elementType != KtTokens.BY_KEYWORD ||
    children[1].psi !is KtExpression
  ) {
    return verbatim(node)
  }
  return concat(text("by"), initializer(children[1]))
}

internal fun DocBuilder.initializer(node: ASTNode): Doc {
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
  if (node.isLogical()) {
    return supportedOr({ concat(text(" "), verbatim(node)) }) {
      logical(
        node = node,
        afterEquals = true
      )
    }
  }
  val expression = element(node)
  val parent = node.treeParent.psi
  val declaration = parent is KtProperty ||
      parent is KtBackingField ||
      parent is KtDestructuringDeclaration ||
      parent is KtNamedFunction
  return when {
    declaration &&
        (node.psi is KtCallExpression || node.psi is KtLambdaExpression) -> Doc.IfFits(
          measure = concat(
            text(" "),
            when (node.psi) {
              is KtLambdaExpression -> lambdaHead(node)
              else -> callHead(node)
            }
          ),
          flatDoc = concat(text(" "), expression),
          breakDoc = indent(config.continuationIndent, Doc.HardLine, expression),
          lastResort = true
        )
    node.psi is KtCallExpression ||
        node.psi is KtQualifiedExpression ||
        node.psi is KtLambdaExpression ||
        node.psi is KtIfExpression ||
        node.psi is KtTryExpression ||
        node.isElvis() ||
        node.precedence() != null ||
        node.isParenthesizedInfixChain() ||
        expression.containsHardBreak() -> concat(text(" "), expression)
    else -> group(indent(config.continuationIndent, line, expression))
  }
}

private fun DocBuilder.wrappedBody(node: ASTNode): Doc {
  val expression = element(node)
  val sameLine = concat(text(" "), expression)
  val wrapped = when {
    expression.containsHardBreak() -> sameLine
    else -> group(indent(config.continuationIndent, line, expression))
  }
  val id = bodyParameterGroup ?: return wrapped
  val body = node.unwrappedBody()
  val unwrapped = when (body?.psi) {
    is KtCallExpression -> Doc.IfFits(
      measure = concat(text(" "), callHead(body)),
      flatDoc = sameLine,
      breakDoc = indent(config.continuationIndent, Doc.HardLine, expression),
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

private fun DocBuilder.signatureMeasured(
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
    undecidedDoc = Doc.IfShortLine(
      maxWidth = SHORT_SIGNATURE,
      shortDoc = emptyDoc,
      longDoc = tooWide,
      measureExactly = true
    )
  )
}

internal fun DocBuilder.parameters(node: ASTNode): Doc {
  val parameters = node
    .significantChildren()
    .filter { it.psi is KtParameter }
  return commaList(
    node = node,
    isItem = { it.psi is KtParameter },
    item = ::parameter,
    forceBreak = parameters.size >= 2 &&
        parameters.any {
          (it.psi as KtParameter).declaresSomething()
        },
    id = parameterGroups.getOrPut(node, ::GroupId)
  )
}

/** Whether the parameter has more than a name and a type, which makes a parameter list hard to scan inline. */
private fun KtParameter.declaresSomething(): Boolean {
  val type = when (val element = typeReference?.typeElement) {
    is KtNullableType -> element.innerType
    else -> element
  }
  return hasDefaultValue() ||
      hasValOrVar() ||
      isVarArg ||
      type is KtFunctionType ||
      modifierList
        ?.annotationEntries
        .orEmpty()
        .isNotEmpty()
}

internal fun DocBuilder.parameter(node: ASTNode): Doc = supportedOr({ verbatim(node) }) {
  declaration(
    node = node,
    annotationsOnOwnLine = false
  )
}

/**
 * With a primary constructor that has parameters, supertypes break exactly when its parameter list breaks. Otherwise
 * they break when they don't fit. A broken list keeps the first supertype on the header line, except in an object
 * literal.
 */
private fun DocBuilder.superTypes(node: ASTNode): Doc {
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
  val supported = code.size == entries.size * 2 - 1 &&
      code.indices.all { (it % 2 == 0) == (code[it] in entries) } &&
      comments
        .first()
        .isEmpty() &&
      significant.last() == entries.last() &&
      entries.none(ASTNode::endsWithLineComment)
  if (
    !supported ||
    (literal && comments.any(List<ASTNode>::isNotEmpty))
  ) {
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
      val inline = comments[index].all(ASTNode::leadsItem)
      val endOfLine = comments[index].takeWhile { !inline && !it.hasLineBreakBefore }
      items += text(",")
      items += Doc.Concat(
        endOfLine.map {
          concat(text(" "), comment(it))
        }
      )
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
    doc = indent(config.continuationIndent, Doc.Concat(items)),
    id = id
  )
}

private fun DocBuilder.returnType(node: ASTNode): Doc? {
  val function = node.treeParent.psi as? KtNamedFunction ?: return null
  if (function.typeReference?.node != node) return null
  val parameters = function
    .valueParameterList
    ?.node
    ?.let(parameterGroups::get)
    ?: return null
  val type = typeReference(node)
  return Doc.IfGroupBreaks(
    id = parameters,
    breakDoc = type,
    flatDoc = type.flat()
  )
}

internal fun DocBuilder.typeReference(node: ASTNode): Doc = supportedOr({ verbatim(node) }) {
  typeElement(node)
}

private fun DocBuilder.typeElement(node: ASTNode): Doc {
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
      child.psi is KtTypeArgumentList -> typeList(child)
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

internal fun DocBuilder.typeList(node: ASTNode): Doc = commaList(
  node = node,
  isItem = { it.psi is KtTypeProjection || it.psi is KtTypeParameter },
  item = ::typePart,
  forceBreak = false,
  id = null,
  open = KtTokens.LT,
  close = KtTokens.GT,
  lastResort = true
)

private fun DocBuilder.typeConstraints(node: ASTNode): Doc = supportedOr({ verbatim(node) }) {
  val children = node.significantChildren()
  val afterComma = children.indices.filter { index ->
    children[index].isComment &&
        children
          .subList(0, index)
          .lastOrNull { !it.isComment }
          ?.elementType == KtTokens.COMMA
  }
  val leading = afterComma.filter { index ->
    children[index].leadsItem &&
        children
          .drop(index + 1)
          .firstOrNull { !it.leadsItem }
          ?.psi is KtTypeConstraint
  }
  val beforeComma = children.indices.filter { children[it].isComment && it !in afterComma }
  if (beforeComma.any { !children[it].isInlineComment }) {
    throw Unsupported()
  }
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
      index in beforeComma ||
          (child.isComment && !child.hasLineBreakBefore) -> parts += concat(text(" "), comment(child))
      child.isComment -> {
        parts += pending ?: Doc.HardLine
        parts += comment(child)
        pending = Doc.HardLine
      }
      else -> throw Unsupported()
    }
  }
  Doc.AtColumn(Doc.Concat(parts))
}

private fun DocBuilder.typePart(node: ASTNode): Doc = supportedOr({ verbatim(node) }) {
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
      child.elementType == KtTokens.IDENTIFIER ||
          child.elementType == KtTokens.MUL -> text(child.text)
      child.elementType == KtTokens.COLON -> text(" : ")
      else -> throw Unsupported()
    }
  }
  Doc.Concat(parts)
}

private fun DocBuilder.destructuringEntries(node: ASTNode): Doc {
  val children = node.significantChildren()
  val open = children.indexOfFirst { it.elementType == KtTokens.LPAR }
  val close = children.indexOfFirst { it.elementType == KtTokens.RPAR }
  val declaration = node.psi as KtDestructuringDeclaration
  val valOrVar = children
    .take(open)
    .any {
      it.elementType == KtTokens.VAL_KEYWORD ||
          it.elementType == KtTokens.VAR_KEYWORD
    }
  if (
    !valOrVar ||
    !declaration.isParenthesizedNames ||
    children
      .subList(open, close)
      .any(ASTNode::isComment)
  ) {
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
        listOfNotNull(
          text(", ")
            .takeIf { index > 0 },
          entry
        )
      }
    ),
    text(")")
  )
}

internal fun DocBuilder.annotation(node: ASTNode): Doc = supportedOr({ verbatim(node) }) {
  if (node.psi !is KtAnnotationEntry && node.psi !is KtAnnotation) {
    throw Unsupported()
  }
  val parts = mutableListOf<Doc>()
  var previous: ASTNode? = null
  for (child in node.significantChildren()) {
    if (
      child.psi is KtAnnotationEntry &&
      previous?.psi is KtAnnotationEntry
    ) {
      parts += text(" ")
    }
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
}

private fun DocBuilder.constructorCallee(node: ASTNode): Doc {
  val type = node
    .significantChildren()
    .singleOrNull { it.psi is KtTypeReference }
    ?: throw Unsupported()
  if (node.significantChildren().size != 1) throw Unsupported()
  return typeReference(type)
}

private fun DocBuilder.delegationCall(
  node: ASTNode
): Doc = supportedOr({ verbatim(node) }) {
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
}

private fun DocBuilder.superTypeEntry(
  node: ASTNode
): Doc = supportedOr({ verbatim(node) }) {
  val parts = mutableListOf<Doc>()
  for (child in node.significantChildren()) {
    parts += when {
      child.isComment -> throw Unsupported()
      child.psi is KtTypeReference -> typeReference(child)
      child.psi is KtConstructorCalleeExpression -> constructorCallee(child).let { callee ->
        when {
          (node.psi as? KtSuperTypeCallEntry)?.valueArguments.isNullOrEmpty() -> callee
          else -> Doc.IfFits(
            measure = concat(callee.flat(), text("(")),
            flatDoc = callee.flat(),
            breakDoc = callee
          )
        }
      }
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
}

internal fun DocBuilder.objectLiteral(node: ASTNode): Doc {
  val declaration = node
    .significantChildren()
    .singleOrNull { it.psi is KtObjectDeclaration }
    ?: throw Unsupported()
  if (node.significantChildren().size != 1) throw Unsupported()
  return declaration(
    node = declaration,
    annotationsOnOwnLine = false
  )
}

private fun DocBuilder.classBody(node: ASTNode): Doc = when {
  node.childList()
    .none { it.psi is KtEnumEntry } -> braces(
      node = node,
      declarations = true
    )
  else -> supportedOr({ verbatim(node) }) {
    braces(
      node = node,
      declarations = true
    )
  }
}

internal fun DocBuilder.enumEntry(node: ASTNode): Doc {
  val children = node.childList()
  val code = children.take(children.enumEntryCodeSize())
  val core = code.takeWhile { it.elementType !in enumEntryTerminators }
  val terminators = code.drop(core.size)
  if (
    terminators.any(ASTNode::isComment) ||
    core.lastOrNull { !it.isWhitespace }?.endsWithLineComment == true
  ) {
    throw Unsupported()
  }
  val isLast = generateSequence(
    node.treeNext,
    ASTNode::getTreeNext
  )
  .none { it.psi is KtEnumEntry }
  val comma = when {
    !isLast || config.trailingCommas -> text(",")
    else -> emptyDoc
  }
  val semicolon = when {
    terminators.none { it.elementType == KtTokens.SEMICOLON } -> emptyDoc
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

private fun DocBuilder.enumEntryArguments(node: ASTNode): Doc = arguments(
  node.findChildByType(KtNodeTypes.SUPER_TYPE_CALL_ENTRY)
    ?.findChildByType(KtNodeTypes.VALUE_ARGUMENT_LIST)
    ?: throw Unsupported()
)

internal fun DocBuilder.script(node: ASTNode): Doc {
  val block = node
    .childList()
    .singleOrNull { it.psi is KtBlockExpression }
    ?: throw Unsupported()
  return Doc.Concat(
    members(
      nodes = block.childList(),
      member = ::element
    )
  )
}

internal fun DocBuilder.scriptInitializer(node: ASTNode): Doc = element(
  node.significantChildren()
    .singleOrNull()
    ?: throw Unsupported()
)

internal fun DocBuilder.imports(node: ASTNode): Doc {
  if (
    node.comments()
      .isNotEmpty()
  ) {
    return verbatim(node)
  }
  val parts = mutableListOf<Doc>()
  (node.psi as KtImportList).imports.forEachIndexed { index, import ->
    if (index > 0) parts += Doc.HardLine
    parts += text(import.node.compactText())
  }
  return Doc.Concat(parts)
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
