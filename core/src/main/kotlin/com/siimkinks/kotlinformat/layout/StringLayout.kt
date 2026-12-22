package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.rawStringTrim
import com.siimkinks.kotlinformat.syntax.KtBlockStringTemplateEntry
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.children
import com.siimkinks.kotlinformat.syntax.descendantsOfType
import com.siimkinks.kotlinformat.syntax.firstChild
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.lexer.KtTokens

internal fun DocBuilder.string(node: SyntaxNode): Doc = when {
  node.isRawString() && node.rawStringTrim() != null -> trimmedRawString(node)
    ?: plainString(node)
  else -> plainString(node)
}

private fun SyntaxNode.isRawString() = firstChild
  ?.let { it.elementType == KtTokens.OPEN_QUOTE && it.textLength == 3 } == true

private fun DocBuilder.trimmedRawString(node: SyntaxNode): Doc? {
  val margin = node.rawStringTrim() == "trimMargin"
  val children = node.childList()
  if (
    children.first().elementType != KtTokens.OPEN_QUOTE ||
    children.last().elementType != KtTokens.CLOSING_QUOTE
  ) {
    return null
  }
  val lines = mutableListOf(mutableListOf<Any>())
  for (child in children.subList(1, children.size - 1)) {
    when {
      child.elementType == KtNodeTypes.LITERAL_STRING_TEMPLATE_ENTRY -> child
        .text
        .split('\n')
        .forEachIndexed { index, part ->
          if (index > 0) lines += mutableListOf<Any>()
          if (part.isNotEmpty()) lines.last() += part
        }
      !margin || '\n' in child.text -> return null
      else -> lines.last() += child
    }
  }
  fun List<Any>.isBlank() = all { it is String && it.isBlank() }
  if (
    lines.size < 3 ||
    !lines
      .first()
      .isBlank() ||
    !lines
      .last()
      .isBlank()
  ) {
    return null
  }
  val content = lines.subList(1, lines.size - 1)
  val indents = content.map { line ->
    val leading = line
      .firstOrNull() as? String
      ?: ""
    val whitespace = leading.takeWhile(Char::isWhitespace)
    if ('\t' in whitespace) return null
    whitespace.length
  }
  val minIndent = content
    .indices
    .filterNot {
      content[it].isBlank()
    }
    .minOfOrNull(indents::get)
    ?: return null
  val docs = content.mapIndexed { index, line ->
    when {
      line.isBlank() &&
          ((margin && line.isNotEmpty()) || indents[index] > minIndent) -> return null
      line.isBlank() -> emptyDoc
      else -> {
        val leading = line
          .first() as? String
          ?: return null
        if (
          margin &&
          !leading
            .trimStart()
            .startsWith("|")
        ) {
          return null
        }
        val text = when {
          margin -> leading.trimStart()
          else -> leading.drop(minIndent)
        }
        Doc.Concat(
          listOf(text(text)) +
              line.drop(1)
                .map { part ->
                  when (val entry = part as? SyntaxNode) {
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
        Doc.Concat(
          docs.map {
            concat(Doc.HardLine, it)
          }
        )
      ),
      Doc.HardLine,
      text("\"\"\"")
    )
  )
}

private fun DocBuilder.plainString(
  node: SyntaxNode
): Doc = when {
  node.descendantsOfType<KtBlockStringTemplateEntry>()
    .isNotEmpty() -> Doc.Concat(
      node.childList()
        .map { child ->
          when (child) {
            is KtBlockStringTemplateEntry -> templateEntry(child)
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

private fun DocBuilder.templateEntry(
  entry: KtBlockStringTemplateEntry
): Doc {
  val expression = entry.expression ?: throw Unsupported()
  if (
    entry
      .comments()
      .isNotEmpty()
  ) {
    throw Unsupported()
  }
  val doc = inTemplate {
    element(expression)
      .flat()
  }
  return when (doc.flatWidth()) {
    null -> Doc.AtLineIndent(
      concat(
        text(
          entry
            .firstChild
            ?.text
            .orEmpty()
        ),
        indent(config.indent, Doc.HardLine, element(expression)),
        Doc.HardLine,
        text("}")
      )
    )
    else -> concat(
      text(
        entry
          .firstChild
          ?.text
          .orEmpty()
      ),
      doc,
      text("}")
    )
  }
}
