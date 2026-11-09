package com.siimkinks.kotlinformat

import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.DynamicContainer
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import kotlin.random.Random

/**
 * Each `fixtures/<name>.input.kt` must format to `fixtures/<name>.expected.kt`, and likewise each `.input.kts` as a
 * script. The expected file must be a fixed point of the formatter, and must still be the output after its whitespace
 * is perturbed outside verbatim fallbacks.
 */
class FixtureTest {
  @TestFactory
  fun fixtures(): List<DynamicContainer> {
    val directory = File(checkNotNull(javaClass.getResource("/fixtures")).toURI())
    return directory
      .listFiles { file -> file.nameWithoutExtension.endsWith(INPUT_SUFFIX) }
      .orEmpty()
      .sortedBy(File::getName)
      .map { input ->
        val name = input.nameWithoutExtension.removeSuffix(INPUT_SUFFIX)
        val isScript = input.extension == "kts"
        val expected = File(directory, "$name$EXPECTED_SUFFIX.${input.extension}")
        DynamicContainer.dynamicContainer(
          name,
          listOf(
            DynamicTest.dynamicTest("formats input") {
              assertWithMessage(name)
                .that(
                  formatter.format(
                    source = input.readText(),
                    isScript = isScript
                  )
                )
                .isEqualTo(expected.readText())
            },
            DynamicTest.dynamicTest("idempotent") {
              assertWithMessage(name)
                .that(
                  formatter.format(
                    source = expected.readText(),
                    isScript = isScript
                  )
                )
                .isEqualTo(expected.readText())
            },
            DynamicTest.dynamicTest("ignores whitespace") {
              assertIgnoresWhitespace(
                name = name,
                expected = expected.readText(),
                isScript = isScript
              )
            }
          )
        )
      }
  }

  private fun assertIgnoresWhitespace(name: String, expected: String, isScript: Boolean) {
    val result = formatter.formatWithDiagnostics(
      source = expected,
      isScript = isScript
    )
    assertWithMessage("$name: expected file is changed by rewrite rules")
      .that(result.rewritten)
      .isEqualTo(expected)
    val random = Random(name.hashCode())
    repeat(PERTURBATIONS) { attempt ->
      val perturbed = perturbWhitespace(
        source = expected,
        fallbacks = result.fallbacks,
        random = random
      )
      assertWithMessage("$name, perturbation #$attempt of:\n$perturbed")
        .that(
          formatter.format(
            source = perturbed,
            isScript = isScript
          )
        )
        .isEqualTo(expected)
    }
  }

  companion object {
    private const val INPUT_SUFFIX = ".input"
    private const val EXPECTED_SUFFIX = ".expected"
    private const val PERTURBATIONS = 10
    private val formatter = KotlinFormatter()

    @JvmStatic
    @AfterAll
    fun tearDown() {
      formatter.close()
    }
  }
}
