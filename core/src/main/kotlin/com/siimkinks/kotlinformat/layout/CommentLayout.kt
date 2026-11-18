package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.compactText
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

internal fun KtFile.kdocsAfterCode() = node
  .comments()
  .count { it.elementType == KtTokens.DOC_COMMENT && !it.startsLine }

internal fun DocBuilder.normalized(node: ASTNode): Doc = when {
  node.comments()
    .isNotEmpty() -> verbatim(node)
  else -> text(node.compactText())
}

internal fun DocBuilder.comment(node: ASTNode): Doc {
  if (node.elementType == KtTokens.DOC_COMMENT) {
    when {
      node.startsLine -> kdoc(node.text)?.let {
        return it
      }
      else -> hasKDocAfterCode = true
    }
  }
  val text = node.text.trimEnd()
  val lines = text.split('\n')
  if (lines.size == 1) return text(text)
  val starred = lines
    .drop(1)
    .filter(String::isNotBlank)
    .all {
      it.trimStart()
        .startsWith("*")
    }
  val start = node.startOffset
  val lineIndent = indentOfLineAt(start)
  if (!starred) {
    addAnchoredComment(
      maxOf(source.lastIndexOf('\n', startIndex = start - 1), 0) until start + text.length
    )
  }
  val parts = mutableListOf(
    text(
      lines
        .first()
        .trimEnd()
    )
  )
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

internal fun DocBuilder.verbatim(node: ASTNode): Doc {
  val start = node.startOffset
  val text = node.text.trimEnd()
  addFallback(
    Fallback(
      start = when {
        '\n' in text -> maxOf(source.lastIndexOf('\n', startIndex = start - 1), 0)
        else -> start
      },
      end = start + text.length,
      elementType = node.elementType.toString()
    )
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

private fun reindented(
  code: String,
  baseIndent: Int
): List<Doc> {
  val lines = code.split('\n')
  val parts = mutableListOf<Doc>()
  lines.forEachIndexed { index, line ->
    var content = line
    if (index > 0) {
      parts += Doc.HardLine
      val leading = line
        .takeWhile { it == ' ' || it == '\t' }
        .length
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
    .collectElementsOfType(
      node.psi,
      KtStringTemplateExpression::class.java
    )
    .filter { '\n' in it.text }
    .map { (it.textRange.startOffset - start) until (it.textRange.endOffset - start) }
    .sortedBy(IntRange::first)
  val outermost = mutableListOf<IntRange>()
  for (range in ranges) {
    if (outermost.isEmpty() || range.first > outermost.last().last) {
      outermost += range
    }
  }
  return outermost
}

private fun DocBuilder.indentOfLineAt(offset: Int): Int {
  val lineStart = source.lastIndexOf('\n', startIndex = offset - 1) + 1
  var end = lineStart
  while (
    end < source.length &&
    (source[end] == ' ' || source[end] == '\t')
  ) {
    end++
  }
  return end - lineStart
}
