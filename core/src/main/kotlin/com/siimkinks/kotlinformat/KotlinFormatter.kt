package com.siimkinks.kotlinformat

import com.siimkinks.kotlinformat.check.SyntaxEquivalence
import com.siimkinks.kotlinformat.layout.DocBuilder
import com.siimkinks.kotlinformat.layout.DocPrinter
import com.siimkinks.kotlinformat.layout.Fallback
import com.siimkinks.kotlinformat.parse.KotlinParser
import com.siimkinks.kotlinformat.rewrite.RuleEngine
import com.siimkinks.kotlinformat.rewrite.defaultRules
import org.jetbrains.kotlin.psi.KtFile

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
    rules = defaultRules(config).filterNot { it.id in config.disabledRules }
  )

  /** Formats [source]. Set [isScript] for `.kts` files. */
  public fun format(source: String, isScript: Boolean = false): String = formatWithDiagnostics(
    source = source,
    isScript = isScript
  ).output

  internal fun formatWithDiagnostics(source: String, isScript: Boolean = false): FormatResult {
    val rewritten = ruleEngine.rewrite(
      source = normalizeLineEndings(source),
      isScript = isScript
    )
    val rewrittenFile = parser.parse(
      source = rewritten,
      isScript = isScript
    )
    val builder = DocBuilder(
      config = config,
      file = rewrittenFile
    )
    val output = DocPrinter(maxWidth = config.maxLineLength).print(builder.build())
    val difference = SyntaxEquivalence.firstDifference(
      expected = rewrittenFile,
      actual = parseOutput(
        output = output,
        isScript = isScript
      )
    )
    if (difference != null) throw FormatException.NonEquivalentOutput(difference)
    return FormatResult(
      output = output,
      rewritten = rewritten,
      fallbacks = builder.fallbacks,
      anchoredComments = builder.anchoredComments
    )
  }

  override fun close() {
    parser.close()
  }

  private fun parseOutput(output: String, isScript: Boolean): KtFile = try {
    parser.parse(
      source = output,
      isScript = isScript
    )
  } catch (e: FormatException.SyntaxError) {
    throw FormatException.InvalidOutput(
      line = e.line,
      column = e.column,
      description = e.description,
      outputLine = output
        .lines()
        .getOrElse(e.line - 1) { "" }
    )
  }

  private fun normalizeLineEndings(source: String) = source
    .replace("\r\n", "\n")
    .replace('\r', '\n')

  public companion object {
    /** The formatter version. Output can differ between versions, so a `.kotlinformat` file can require one. */
    public val VERSION: String = checkNotNull(KotlinFormatter::class.java.getResource("version.txt"))
      .readText()
      .trim()
  }
}

/** [fallbacks] are the nodes emitted verbatim, as ranges in [rewritten]. */
internal data class FormatResult(
  val output: String,
  val rewritten: String,
  val fallbacks: List<Fallback>,
  val anchoredComments: List<IntRange>
)
