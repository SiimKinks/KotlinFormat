package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.FormatException
import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.parse.KotlinParser
import com.siimkinks.kotlinformat.parse.comments
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.lexer.KotlinLexer
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtFile

internal class Rewritten(
  val text: String,
  val file: KtFile
)

/** Runs rules in their fixed order, repeating whole passes until no rule produces an edit. */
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
        isScript = isScript
      )
    } catch (e: FormatException.SyntaxError) {
      val offset = history.inputOffset(
        text.offsetOf(
          line = e.line,
          column = e.column
        )
      )
      throw FormatException.SyntaxError(
        line = source.lineAt(offset),
        column = source.columnAt(offset),
        description = e.description
      )
    }
    var pass = 1
    while (true) {
      var changed = false
      for (rule in rules) {
        val edits = rule.edits(file)
        val edited = text.applyEdits(edits)
        if (edited == text) continue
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
            isScript = isScript
          )
        } catch (e: FormatException.SyntaxError) {
          throw failure(
            source = source,
            ruleId = rule.id,
            offset = (history + listOf(edits)).inputOffset(
              edited.offsetOf(
                line = e.line,
                column = e.column
              )
            ),
            description = "produced code that does not parse (${e.description})"
          )
        }
        val comments = file.node.comments()
        val editedComments = editedFile.node.comments()
        val changedComment = (0 until maxOf(comments.size, editedComments.size)).firstOrNull {
          comments.getOrNull(it)?.commentKey() != editedComments.getOrNull(it)?.commentKey()
        }
        if (changedComment != null) {
          throw failure(
            source = source,
            ruleId = rule.id,
            offset = when {
              changedComment < comments.size -> history.inputOffset(comments[changedComment].startOffset)
              else -> (history + listOf(edits)).inputOffset(editedComments[changedComment].startOffset)
            },
            description = "removed or changed a comment"
          )
        }
        history += edits
        file = editedFile
        text = edited
        changed = true
      }
      if (!changed) {
        return Rewritten(
          text = text,
          file = file
        )
      }
      pass++
    }
  }
}

private fun ASTNode.commentKey() = text
  .trim()
  .collapseWhitespace()

private fun failure(source: String, ruleId: String, offset: Int, description: String): FormatException.RuleFailure {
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
    KtTokens.BLOCK_COMMENT, KtTokens.DOC_COMMENT -> indent until lexer.tokenEnd
    else -> IntRange.EMPTY
  }
  val lineStarts = listOf(0) + comment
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
  while (end < length && (this[end] == ' ' || this[end] == '\t')) end++
  return end - start
}

private fun String.lineAt(offset: Int) = substring(0, offset).count { it == '\n' } + 1

private fun String.columnAt(offset: Int) = offset - lastIndexOf('\n', startIndex = offset - 1)

private fun String.offsetOf(line: Int, column: Int): Int =
  (1 until line).fold(0) { lineStart, _ -> indexOf('\n', startIndex = lineStart) + 1 } + column - 1

private fun List<List<TextEdit>>.inputOffset(offset: Int): Int = foldRight(offset) { edits, position ->
  edits.offsetBefore(position)
}

private fun List<TextEdit>.offsetBefore(offset: Int): Int {
  var shift = 0
  for (edit in sortedWith(compareBy(TextEdit::start, TextEdit::end))) {
    val start = edit.start + shift
    when {
      offset < start -> break
      offset < start + edit.replacement.length -> return edit.start
    }
    shift += edit.replacement.length - (edit.end - edit.start)
  }
  return offset - shift
}
