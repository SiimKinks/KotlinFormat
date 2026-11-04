package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.collapseWhitespace
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtModifierKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBackingField
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtClassInitializer
import org.jetbrains.kotlin.psi.KtConstructorDelegationCall
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportList
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtParameterList
import org.jetbrains.kotlin.psi.KtPrimaryConstructor
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtPropertyDelegate
import org.jetbrains.kotlin.psi.KtScript
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtSuperTypeList
import org.jetbrains.kotlin.psi.KtSuperTypeListEntry
import org.jetbrains.kotlin.psi.KtTypeConstraintList
import org.jetbrains.kotlin.psi.KtTypeParameterList
import org.jetbrains.kotlin.psi.KtTypeReference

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

  val fallbacks: List<Fallback>
    field = mutableListOf()

  fun build(): Doc {
    val parts = members(
      nodes = file.node.childList(),
      member = ::element,
      blankLineAfter = { it.psi is KtPackageDirective || it.psi is KtImportList }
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
    is KtPackageDirective -> normalized(node)
    is KtImportList -> imports(node)
    is KtScript -> script(node)
    is KtClass, is KtObjectDeclaration, is KtNamedFunction, is KtProperty, is KtClassInitializer,
    is KtSecondaryConstructor -> declaration(
      node = node,
      annotationsOnOwnLine = true
    )
    else -> when (node.elementType) {
      KtTokens.SEMICOLON -> text(";")
      else -> throw Unsupported()
    }
  }

  private fun members(
    nodes: List<ASTNode>,
    member: (ASTNode) -> Doc,
    blankLineAfter: (ASTNode) -> Boolean = { false }
  ): List<Doc> {
    val parts = mutableListOf<Doc>()
    var lineStart: ASTNode? = null
    var lineEndsWithComment = false
    var newlines = 0
    for (node in nodes) {
      if (node.isWhitespace) {
        newlines += node.text.count { it == '\n' }
        continue
      }
      if (node.textLength == 0) continue
      val sameLine = lineStart != null && !lineEndsWithComment && newlines == 0
      when {
        sameLine && node.elementType == KtTokens.SEMICOLON -> parts += text(";")
        sameLine && node.isComment -> parts += concat(text(" "), comment(node))
        else -> {
          if (lineStart != null) {
            parts += when {
              blankLineAfter(lineStart) || newlines >= 2 -> blankLine
              else -> Doc.HardLine
            }
          }
          parts += when {
            node.isComment -> comment(node)
            else -> member(node)
          }
          lineStart = node
        }
      }
      lineEndsWithComment = node.endsWithLineComment
      newlines = 0
    }
    return parts
  }

  private fun declaration(node: ASTNode, annotationsOnOwnLine: Boolean): Doc {
    val significant = node
      .childList()
      .filterNot { it.isWhitespace || it.textLength == 0 }
    val leading = significant.takeWhile(ASTNode::isComment)
    val trailing = significant
      .drop(leading.size)
      .takeLastWhile(ASTNode::isComment)
    val core = significant.subList(leading.size, significant.size - trailing.size)
    if (core.isEmpty() || core.any(ASTNode::isComment)) throw Unsupported()

    val header = Header()
    core.forEachIndexed { index, child ->
      header.emit(
        node = child,
        previous = core.getOrNull(index - 1),
        next = core.getOrNull(index + 1),
        annotationsOnOwnLine = annotationsOnOwnLine
      )
    }
    val parts = mutableListOf<Doc>()
    leading.forEach { parts += concat(comment(it), Doc.HardLine) }
    parts += header.parts
    trailing.forEach { comment ->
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
    next: ASTNode?,
    annotationsOnOwnLine: Boolean
  ) {
    val type = node.elementType
    when (val psi = node.psi) {
      is KtModifierList -> prefix(
        modifiers(
          node = node,
          annotationsOnOwnLine = annotationsOnOwnLine
        )
      )
      is KtTypeParameterList -> when (previous?.elementType) {
        KtTokens.IDENTIFIER -> attach(verbatim(node), node)
        else -> word(verbatim(node), node)
      }
      is KtParameterList -> attach(parameters(node), node)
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
      is KtSuperTypeList -> word(
        superTypes(
          node = node,
          breakable = (node.treeParent.psi as? KtClass)?.hasPrimaryConstructor() != true
        ),
        node
      )
      is KtClassBody -> word(classBody(node), node)
      is KtBlockExpression -> word(block(node), node)
      is KtPropertyAccessor -> line(
        indent(
          config.indent,
          Doc.HardLine,
          verbatim(node)
        ),
        node
      )
      is KtTypeReference, is KtTypeConstraintList, is KtPropertyDelegate, is KtBackingField,
      is KtConstructorDelegationCall -> word(verbatim(node), node)
      else -> when {
        type == KtTokens.DOT -> dot()
        type == KtTokens.COLON -> when (next?.psi) {
          is KtSuperTypeList, is KtConstructorDelegationCall -> word(text(":"), node)
          else -> attach(text(":"), node)
        }
        previous?.elementType == KtTokens.EQ && psi is KtExpression -> when (psi.parent) {
          is KtParameter -> word(verbatim(node), node)
          else -> attach(initializer(node), node)
        }
        type == KtTokens.IDENTIFIER || type == KtTokens.EQ || type is KtKeywordToken -> word(text(node.text), node)
        else -> throw Unsupported()
      }
    }
  }

  private fun modifiers(node: ASTNode, annotationsOnOwnLine: Boolean): Doc {
    val parts = mutableListOf<Doc>()
    for (child in node.childList()) {
      when {
        child.isWhitespace || child.textLength == 0 -> Unit
        child.isComment -> throw Unsupported()
        child.elementType is KtModifierKeywordToken -> parts += text("${child.text} ")
        else -> {
          parts += verbatim(child)
          parts += when {
            annotationsOnOwnLine -> Doc.HardLine
            else -> text(" ")
          }
        }
      }
    }
    return Doc.Concat(parts)
  }

  private fun initializer(node: ASTNode): Doc {
    val expression = element(node)
    return when {
      '\n' in node.text -> concat(text(" "), expression)
      else -> group(
        indent(
          config.continuationIndent,
          line,
          expression
        )
      )
    }
  }

  private fun parameters(node: ASTNode): Doc {
    if (PsiTreeUtil.findChildOfType(node.psi, PsiComment::class.java) != null) return verbatim(node)
    val significant = node
      .childList()
      .filterNot(ASTNode::isWhitespace)
    val parameters = significant.filter { it.psi is KtParameter }
    val trailingComma = significant.size >= 2 && significant[significant.size - 2].elementType == KtTokens.COMMA
    val commas = (parameters.size - 1).coerceAtLeast(0) + when {
      trailingComma -> 1
      else -> 0
    }
    if (significant.size != 2 + parameters.size + commas) return verbatim(node)
    if (parameters.isEmpty()) return text("()")

    val items = mutableListOf<Doc>()
    parameters.forEachIndexed { index, parameter ->
      if (index > 0) items += concat(text(","), line)
      items += parameter(parameter)
    }
    if (trailingComma) items += text(",")
    return group(
      text("("),
      indent(
        config.indent,
        softLine,
        Doc.Concat(items)
      ),
      softLine,
      text(")"),
      forceBreak = trailingComma
    )
  }

  private fun parameter(node: ASTNode): Doc = try {
    declaration(
      node = node,
      annotationsOnOwnLine = false
    )
  } catch (_: Unsupported) {
    verbatim(node)
  }

  private fun superTypes(node: ASTNode, breakable: Boolean): Doc {
    val significant = node
      .childList()
      .filterNot(ASTNode::isWhitespace)
    val entries = significant.filter { it.psi is KtSuperTypeListEntry }
    if (significant.size != entries.size * 2 - 1 || entries.any(ASTNode::endsWithLineComment)) return verbatim(node)
    val items = mutableListOf<Doc>()
    entries.forEachIndexed { index, entry ->
      if (index > 0) {
        items += text(",")
        items += when {
          breakable -> line
          else -> text(" ")
        }
      }
      items += verbatim(entry)
    }
    return group(
      indent(
        config.continuationIndent,
        Doc.Concat(items)
      )
    )
  }

  private fun classBody(node: ASTNode): Doc {
    val children = node.childList()
    if (children.any { it.psi is KtEnumEntry }) return verbatim(node)
    return braces(
      node = node,
      member = ::element
    )
  }

  private fun block(node: ASTNode): Doc = braces(
    node = node,
    member = ::element
  )

  private fun braces(node: ASTNode, member: (ASTNode) -> Doc): Doc {
    val children = node.childList()
    if (children.firstOrNull()?.elementType != KtTokens.LBRACE || children.last().elementType != KtTokens.RBRACE) {
      throw Unsupported()
    }
    val members = members(
      nodes = children.subList(1, children.size - 1),
      member = member
    )
    return when {
      members.isEmpty() -> text("{}")
      else -> concat(
        text("{"),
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

  private fun imports(node: ASTNode): Doc {
    if (PsiTreeUtil.findChildOfType(node.psi, PsiComment::class.java) != null) return verbatim(node)
    val parts = mutableListOf<Doc>()
    (node.psi as KtImportList).imports.forEachIndexed { index, import ->
      if (index > 0) parts += Doc.HardLine
      parts += text(import.text.collapseWhitespace())
    }
    return Doc.Concat(parts)
  }

  private fun normalized(node: ASTNode): Doc = when {
    PsiTreeUtil.findChildOfType(node.psi, PsiComment::class.java) != null -> verbatim(node)
    else -> text(node.text.collapseWhitespace())
  }

  private fun comment(node: ASTNode): Doc {
    val lines = node.text.lines()
    val continuation = lines
      .drop(1)
      .filter(String::isNotBlank)
    if (continuation.isEmpty() || !continuation.all { it.trimStart().startsWith("*") }) {
      return verbatim(
        node = node,
        record = false
      )
    }
    val parts = mutableListOf<Doc>(text(lines.first().trimEnd()))
    lines
      .drop(1)
      .forEach { line ->
        parts += Doc.HardLine
        if (line.isNotBlank()) parts += text(" ${line.trim()}")
      }
    return Doc.AtLineIndent(Doc.Concat(parts))
  }

  private fun verbatim(node: ASTNode, record: Boolean = true): Doc {
    val start = node.startOffset
    val text = node.text.trimEnd()
    if (record) {
      fallbacks += Fallback(
        start = when {
          '\n' in text -> maxOf(source.lastIndexOf('\n', startIndex = start - 1), 0)
          else -> start
        },
        end = start + text.length,
        elementType = node.elementType.toString()
      )
    }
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

private fun ASTNode.childList(): List<ASTNode> = generateSequence(firstChildNode, ASTNode::getTreeNext).toList()

private val ASTNode.isWhitespace get() = elementType == TokenType.WHITE_SPACE

private val ASTNode.isComment get() = psi is PsiComment

private val ASTNode.hasLineBreakBefore get() = treePrev?.let { it.isWhitespace && '\n' in it.text } == true

private val ASTNode.endsWithLineComment
  get() = generateSequence(this, ASTNode::getLastChildNode)
    .last()
    .elementType == KtTokens.EOL_COMMENT
