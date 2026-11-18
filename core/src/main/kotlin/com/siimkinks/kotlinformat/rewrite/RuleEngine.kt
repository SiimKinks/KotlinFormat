package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.FormatException
import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.columnAt
import com.siimkinks.kotlinformat.lineAt
import com.siimkinks.kotlinformat.parse.KotlinParser
import com.siimkinks.kotlinformat.parse.ParseError
import com.siimkinks.kotlinformat.parse.comments
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.lexer.KotlinLexer
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtFile

internal class Rewritten(
  val text: String,
  val file: KtFile
)

/** Runs rules in their fixed order, again and again, until every rule has seen the final text without editing it. */
internal class RuleEngine(
  private val parser: KotlinParser,
  private val rules: List<Rule>,
  private val maxPasses: Int = 10
) {
  fun rewrite(source: String, isScript: Boolean): Rewritten {
    val history = mutableListOf(firstLineDedent(source))
    var text = source.applyEdits(history.single())
    var file = try {
      parser.parse(
        source = text,
        isScript = isScript,
        indexed = true
      )
    } catch (e: ParseError) {
      val offset = history.inputOffset(e.offset)
      throw FormatException.SyntaxError(
        line = source.lineAt(offset),
        column = source.columnAt(offset),
        description = e.description
      )
    }
    var comments: Comments? = null
    var pass = 1
    var unchangedRuns = 0
    while (unchangedRuns < rules.size) {
      for (rule in rules) {
        if (unchangedRuns == rules.size) break
        val edits = rule.edits(file)
        val edited = text.applyEdits(edits)
        if (edited == text) {
          unchangedRuns++
          continue
        }
        if (pass == maxPasses) {
          throw failure(
            source = source,
            ruleId = rule.id,
            offset = history.inputOffset(edits.minOf(TextEdit::start)),
            description = "still made edits after $maxPasses passes"
          )
        }
        val editedFile = try {
          parser.parse(
            source = edited,
            isScript = isScript,
            indexed = true
          )
        } catch (e: ParseError) {
          throw failure(
            source = source,
            ruleId = rule.id,
            offset = (history + listOf(edits)).inputOffset(e.offset),
            description = "produced code that does not parse (${e.description})"
          )
        }
        val before = comments ?: Comments(file.node.comments())
        val after = Comments(editedFile.node.comments())
        val changedComment = (0 until maxOf(before.keys.size, after.keys.size)).firstOrNull {
          before.keys.getOrNull(it) != after.keys.getOrNull(it)
        }
        if (changedComment != null) {
          throw failure(
            source = source,
            ruleId = rule.id,
            offset = when {
              changedComment < before.keys.size -> history.inputOffset(before.offsets[changedComment])
              else -> (history + listOf(edits)).inputOffset(after.offsets[changedComment])
            },
            description = "removed or changed a comment"
          )
        }
        history += edits
        file = editedFile
        text = edited
        comments = after
        unchangedRuns = 0
      }
      pass++
    }
    return Rewritten(
      text = text,
      file = file
    )
  }
}

private class Comments(nodes: List<ASTNode>) {
  val keys = nodes.map { it.commentKey() }
  val offsets = nodes.map(ASTNode::getStartOffset)
}

private fun ASTNode.commentKey() = text
  .trim()
  .collapseWhitespace()

private fun failure(
  source: String,
  ruleId: String,
  offset: Int,
  description: String
): FormatException.RuleFailure {
  val lineStart = source.lastIndexOf('\n', startIndex = offset - 1) + 1
  val lineEnd = source
    .indexOf('\n', startIndex = offset)
    .takeIf { it >= 0 }
    ?: source.length
  return FormatException.RuleFailure(
    ruleId = ruleId,
    line = source.lineAt(offset),
    column = source.columnAt(offset),
    description = description,
    inputLine = source.substring(lineStart, lineEnd)
  )
}

private fun firstLineDedent(source: String): List<TextEdit> {
  val indent = source.indentAt(0)
  if (indent == 0) return emptyList()
  val lexer = KotlinLexer()
  lexer.start(source, indent, source.length)
  val comment = when (lexer.tokenType) {
    KtTokens.BLOCK_COMMENT,
    KtTokens.DOC_COMMENT -> indent until lexer.tokenEnd
    else -> IntRange.EMPTY
  }
  val lineStarts = listOf(0) +
      comment
        .filter { source[it] == '\n' }
        .map { it + 1 }
  return lineStarts.map { start ->
    TextEdit(
      start = start,
      end = start + minOf(source.indentAt(start), indent),
      replacement = ""
    )
  }
}

private fun String.indentAt(start: Int): Int {
  var end = start
  while (end < length && (this[end] == ' ' || this[end] == '\t')) {
    end++
  }
  return end - start
}

private fun List<List<TextEdit>>.inputOffset(offset: Int): Int = foldRight(offset) { edits, position ->
  edits.offsetBefore(position)
}

private fun List<TextEdit>.offsetBefore(offset: Int): Int {
  var shift = 0
  for ((start, end, replacement) in sortedWith(compareBy(TextEdit::start, TextEdit::end))) {
    val shifted = start + shift
    when {
      offset < shifted -> break
      offset < shifted + replacement.length -> return start
    }
    shift += replacement.length - (end - start)
  }
  return offset - shift
}
