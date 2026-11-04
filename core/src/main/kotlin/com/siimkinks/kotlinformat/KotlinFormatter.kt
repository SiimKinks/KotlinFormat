package com.siimkinks.kotlinformat

import com.siimkinks.kotlinformat.check.SyntaxEquivalence
import com.siimkinks.kotlinformat.layout.DocBuilder
import com.siimkinks.kotlinformat.layout.DocPrinter
import com.siimkinks.kotlinformat.parse.KotlinParser
import com.siimkinks.kotlinformat.rewrite.RuleEngine
import com.siimkinks.kotlinformat.rewrite.defaultRules

/**
 * Formats Kotlin source in two stages: configurable rewrite rules that change code without changing its meaning,
 * then a layout pass that rebuilds all whitespace from the syntax tree.
 *
 * Instances hold a compiler environment, are not thread-safe and must be closed.
 */
public class KotlinFormatter(private val config: FormatConfig = FormatConfig()) : AutoCloseable {
  private val parser = KotlinParser()
  private val ruleEngine = RuleEngine(
    parser = parser,
    rules = defaultRules.filterNot { it.id in config.disabledRules }
  )

  public fun format(source: String): String {
    val rewritten = ruleEngine.rewrite(normalizeLineEndings(source))
    val rewrittenFile = parser.parse(rewritten)
    val doc = DocBuilder(config).build(rewrittenFile)
    val output = DocPrinter(maxWidth = config.maxLineLength).print(doc)
    val difference = SyntaxEquivalence.firstDifference(
      expected = rewrittenFile,
      actual = parser.parse(output)
    )
    if (difference != null) throw FormatException.NonEquivalentOutput(difference)
    return output
  }

  override fun close() {
    parser.close()
  }

  private fun normalizeLineEndings(source: String) = source
    .replace("\r\n", "\n")
    .replace('\r', '\n')
}
