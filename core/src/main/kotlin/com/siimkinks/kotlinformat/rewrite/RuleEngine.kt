package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.FormatException
import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.parse.KotlinParser
import com.siimkinks.kotlinformat.parse.comments
import org.jetbrains.kotlin.psi.KtFile

/** Runs rules in their fixed order, repeating whole passes until no rule produces an edit. */
internal class RuleEngine(
  private val parser: KotlinParser,
  private val rules: List<Rule>,
  private val maxPasses: Int = 10
) {
  fun rewrite(source: String, isScript: Boolean): String {
    var text = source
    var file = parser.parse(
      source = text,
      isScript = isScript
    )
    repeat(maxPasses) {
      var changed = false
      for (rule in rules) {
        val edited = text.applyEdits(rule.edits(file))
        if (edited == text) continue
        val editedFile = try {
          parser.parse(
            source = edited,
            isScript = isScript
          )
        } catch (e: FormatException.SyntaxError) {
          throw IllegalStateException("Rule '${rule.id}' produced unparseable code: ${e.message}", e)
        }
        check(file.commentTexts() == editedFile.commentTexts()) { "Rule '${rule.id}' removed or changed a comment" }
        file = editedFile
        text = edited
        changed = true
      }
      if (!changed) return text
    }
    error("Rewrite rules did not converge after $maxPasses passes")
  }
}

private fun KtFile.commentTexts() = node
  .comments()
  .map { it.text.trim().collapseWhitespace() }
