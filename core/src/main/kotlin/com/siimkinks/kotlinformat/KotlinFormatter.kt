package com.siimkinks.kotlinformat

import com.siimkinks.kotlinformat.check.SyntaxEquivalence
import com.siimkinks.kotlinformat.layout.DocBuilder
import com.siimkinks.kotlinformat.layout.DocPrinter
import com.siimkinks.kotlinformat.layout.Fallback
import com.siimkinks.kotlinformat.layout.kdocsAfterCode
import com.siimkinks.kotlinformat.parse.KotlinParser
import com.siimkinks.kotlinformat.parse.ParseError
import com.siimkinks.kotlinformat.rewrite.RuleEngine
import com.siimkinks.kotlinformat.rewrite.defaultRules
import org.jetbrains.kotlin.psi.KtFile

/**
 * Formats Kotlin source in two stages: configurable rewrite rules that change code without changing its meaning, then a
 * layout pass that rebuilds all whitespace from the syntax tree.
 *
 * Instances hold a parser environment, are not thread-safe and must be closed.
 */
public class KotlinFormatter(private val config: FormatConfig = FormatConfig()) : AutoCloseable {
  private val parser = KotlinParser()

  private val ruleEngine = RuleEngine(
    parser = parser,
    rules = defaultRules(config)
      .filterNot { it.id in config.disabledRules }
  )

  /** Formats [source]. Set [isScript] for `.kts` files. */
  public fun format(
    source: String,
    isScript: Boolean = false
  ): String = formatWithDiagnostics(
    source = source,
    isScript = isScript
  )
  .output

  internal fun formatWithDiagnostics(
    source: String,
    isScript: Boolean = false
  ): FormatResult {
    val rewritten = ruleEngine.rewrite(
      source = normalize(source),
      isScript = isScript
    )
    var laidOutFile = rewritten.file
    var laidOutText = rewritten.text
    while (true) {
      val builder = DocBuilder(
        config = config,
        file = laidOutFile
      )
      val printed = DocPrinter(maxWidth = config.maxLineLength)
        .layout(builder.build())
      if (laidOutFile === rewritten.file && printed.text == rewritten.text) {
        return FormatResult(
          output = printed.text,
          rewritten = rewritten.text,
          fallbacks = builder.fallbacks,
          anchoredComments = builder.anchoredComments
        )
      }
      val outputFile = when (printed.text) {
        laidOutText -> laidOutFile
        else -> parseOutput(
          output = printed.text,
          isScript = isScript
        )
      }
      val movedKDoc = builder.hasKDocAfterCode &&
          outputFile.kdocsAfterCode() < laidOutFile.kdocsAfterCode()
      if (movedKDoc || builder.braceGroups.any(printed::broke)) {
        laidOutFile = outputFile
        laidOutText = printed.text
        continue
      }
      val difference = SyntaxEquivalence.firstDifference(
        expected = rewritten.file,
        actual = outputFile
      )
      if (difference != null) {
        throw FormatException.NonEquivalentOutput(difference)
      }
      return FormatResult(
        output = printed.text,
        rewritten = rewritten.text,
        fallbacks = builder.fallbacks,
        anchoredComments = builder.anchoredComments
      )
    }
  }

  override fun close() {
    parser.close()
  }

  private fun parseOutput(
    output: String,
    isScript: Boolean
  ): KtFile = try {
    parser.parse(
      source = output,
      isScript = isScript
    )
  } catch (e: ParseError) {
    val line = output.lineAt(e.offset)
    throw FormatException.InvalidOutput(
      line = line,
      column = output.columnAt(e.offset),
      description = e.description,
      outputLine = output
        .lines()
        .getOrElse(line - 1) { "" }
    )
  }

  private fun normalize(source: String) = source
    .removePrefix("\uFEFF")
    .replace("\r\n", "\n")
    .replace('\r', '\n')

  public companion object {
    /** The formatter version. Output can differ between versions, so a `.kotlinformat` file can require one. */
    public val VERSION: String = checkNotNull(KotlinFormatter::class.java.getResource("version.txt"))
      .readText()
      .trim()
  }
}

/**
 * [fallbacks] are the nodes emitted verbatim, as ranges in the text the last layout pass read: [rewritten], unless
 * layout laid out its own output again, after adding braces or moving a KDoc to its own line.
 */
internal data class FormatResult(
  val output: String,
  val rewritten: String,
  val fallbacks: List<Fallback>,
  val anchoredComments: List<IntRange>
)
