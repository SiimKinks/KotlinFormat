package com.siimkinks.kotlinformat

import com.siimkinks.kotlinformat.layout.Fallback
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.measureTimedValue

/**
 * Formats every Kotlin file under the directories in the `kotlinformat.corpus` system property, with the default
 * options and again at a narrow width, and checks that the formatter neither fails nor changes program structure, and
 * that its output is a fixed point. Run with `./gradlew corpusTest -Pcorpus=<dir>[:<dir>...]`.
 */
@Tag("corpus")
@EnabledIfSystemProperty(
  named = "kotlinformat.corpus",
  matches = ".+"
)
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
    val durations = configs.map { (label, config) ->
      val (outcomes, duration) = measureTimedValue {
        outcomes(
          files = files,
          config = config
        )
      }
      files.zip(outcomes) { file, outcome ->
        when (outcome) {
          is Outcome.Failed -> failures += "$label: ${file.path}: ${outcome.message}"
          Outcome.Unparseable -> if (config == FormatConfig()) unparseable++
          is Outcome.Formatted -> {
            if (config == FormatConfig()) {
              formattedBytes += outcome.length
              outcome.fallbacks.forEach {
                fallbackCounts.merge(it, 1, Int::plus)
              }
            }
            if (!outcome.idempotent) {
              failures += "$label: ${file.path}: not idempotent"
            }
          }
        }
      }
      "$label in $duration"
    }
    val topFallbacks = fallbackCounts
      .entries
      .sortedByDescending(MutableMap.MutableEntry<String, Int>::value)
      .take(15)
      .joinToString("\n") { "  ${it.key}: ${it.value}" }
    println(
      """
        |Corpus: ${files.size} files, ${formattedBytes / 1024} KiB (unparseable: $unparseable)
        |Passes: ${durations.joinToString()}
        |Failures: ${failures.size}
        |${failures.take(MAX_REPORTED_FAILURES).joinToString("\n")}
        |Most common verbatim fallbacks:
        |$topFallbacks
      """.trimMargin()
    )
    check(failures.isEmpty()) { "${failures.size} corpus files failed, see output" }
  }

  private fun outcomes(
    files: List<File>,
    config: FormatConfig
  ): List<Outcome> {
    val outcomes = arrayOfNulls<Outcome>(files.size)
    val next = AtomicInteger()
    val worker = Runnable {
      KotlinFormatter(config).use { formatter ->
        while (true) {
          val index = next.getAndIncrement()
          if (index >= files.size) break
          outcomes[index] = formatter.outcome(files[index])
        }
      }
    }
    val threads = minOf(
      Runtime
        .getRuntime()
        .availableProcessors(),
      files.size
    )
    .coerceAtLeast(1)
    val executor = Executors.newFixedThreadPool(threads) {
      Thread(null, it, "corpus", WORKER_STACK_SIZE)
    }
    try {
      List(threads) {
        executor.submit(worker)
      }
      .forEach(Future<*>::get)
    } finally {
      executor.shutdown()
    }
    return outcomes.map(::checkNotNull)
  }

  private fun KotlinFormatter.outcome(file: File): Outcome {
    val isScript = file.extension == "kts"
    return try {
      val result = formatWithDiagnostics(
        source = file.readText(),
        isScript = isScript
      )
      val second = format(
        source = result.output,
        isScript = isScript
      )
      Outcome.Formatted(
        length = result.output.length,
        fallbacks = result.fallbacks.map(Fallback::elementType),
        idempotent = second == result.output
      )
    } catch (_: FormatException.SyntaxError) {
      Outcome.Unparseable
    } catch (e: Exception) {
      Outcome.Failed("${e.javaClass.simpleName}: ${e.message}")
    }
  }

  private sealed interface Outcome {
    class Formatted(
      val length: Int,
      val fallbacks: List<String>,
      val idempotent: Boolean
    ) : Outcome

    data object Unparseable : Outcome

    class Failed(val message: String) : Outcome
  }

  private companion object {
    const val MAX_REPORTED_FAILURES = 30
    const val WORKER_STACK_SIZE = 16L * 1024 * 1024

    val configs = listOf(
      "default options" to FormatConfig(),
      "maxLineLength = 60" to FormatConfig(maxLineLength = 60)
    )
  }
}
