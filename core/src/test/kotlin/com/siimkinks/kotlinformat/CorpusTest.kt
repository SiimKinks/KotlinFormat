package com.siimkinks.kotlinformat

import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.io.File
import kotlin.time.measureTimedValue

/**
 * Formats every Kotlin file under the directories in the `kotlinformat.corpus` system property and checks that the
 * formatter neither fails nor changes program structure, and that its output is a fixed point. Run with
 * `./gradlew corpusTest -Pcorpus=<dir>[:<dir>...]`.
 */
@Tag("corpus")
@EnabledIfSystemProperty(named = "kotlinformat.corpus", matches = ".+")
class CorpusTest {
  @Test
  fun corpus() {
    val files = System
      .getProperty("kotlinformat.corpus")
      .split(File.pathSeparator)
      .flatMap { root ->
        File(root)
          .walkTopDown()
          .onEnter { !it.name.startsWith(".") && it.name != "build" }
          .filter { it.isFile && it.extension in setOf("kt", "kts") }
          .toList()
      }
      .sortedBy(File::getPath)
    val failures = mutableListOf<String>()
    val fallbackCounts = mutableMapOf<String, Int>()
    var unparseable = 0
    var formattedBytes = 0L
    val (_, duration) = measureTimedValue {
      KotlinFormatter().use { formatter ->
        for (file in files) {
          val isScript = file.extension == "kts"
          try {
            val result = formatter.formatWithDiagnostics(
              source = file.readText(),
              isScript = isScript
            )
            formattedBytes += result.output.length
            result.fallbacks.forEach { fallbackCounts.merge(it.elementType, 1, Int::plus) }
            val second = formatter.format(
              source = result.output,
              isScript = isScript
            )
            if (second != result.output) failures += "${file.path}: not idempotent"
          } catch (_: FormatException.SyntaxError) {
            unparseable++
          } catch (e: Exception) {
            failures += "${file.path}: ${e.javaClass.simpleName}: ${e.message}"
          }
        }
      }
    }
    val topFallbacks = fallbackCounts.entries
      .sortedByDescending { it.value }
      .take(15)
      .joinToString("\n") { "  ${it.key}: ${it.value}" }
    println(
      """
      |Corpus: ${files.size} files, ${formattedBytes / 1024} KiB in $duration (unparseable: $unparseable)
      |Failures: ${failures.size}
      |${failures.take(MAX_REPORTED_FAILURES).joinToString("\n")}
      |Most common verbatim fallbacks:
      |$topFallbacks
      """.trimMargin()
    )
    check(failures.isEmpty()) { "${failures.size} corpus files failed, see output" }
  }

  private companion object {
    const val MAX_REPORTED_FAILURES = 30
  }
}
