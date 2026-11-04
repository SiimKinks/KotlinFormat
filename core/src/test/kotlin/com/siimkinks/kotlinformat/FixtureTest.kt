package com.siimkinks.kotlinformat

import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.DynamicContainer
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File
import kotlin.random.Random

/**
 * Each `fixtures/<name>.input.kt` must format to `fixtures/<name>.expected.kt`. The expected file must be a fixed point
 * of the formatter, and must still be the output after its whitespace is perturbed outside verbatim fallbacks.
 */
class FixtureTest {
  @TestFactory
  fun fixtures(): List<DynamicContainer> {
    val directory = File(checkNotNull(javaClass.getResource("/fixtures")).toURI())
    return directory
      .listFiles { file -> file.name.endsWith(INPUT_SUFFIX) }
      .orEmpty()
      .sortedBy(File::getName)
      .map { input ->
        val name = input.name.removeSuffix(INPUT_SUFFIX)
        val expected = File(directory, "$name$EXPECTED_SUFFIX")
        DynamicContainer.dynamicContainer(
          name,
          listOf(
            DynamicTest.dynamicTest("formats input") {
              assertWithMessage(name)
                .that(formatter.format(input.readText()))
                .isEqualTo(expected.readText())
            },
            DynamicTest.dynamicTest("idempotent") {
              assertWithMessage(name)
                .that(formatter.format(expected.readText()))
                .isEqualTo(expected.readText())
            },
            DynamicTest.dynamicTest("ignores whitespace") {
              assertIgnoresWhitespace(
                name = name,
                expected = expected.readText()
              )
            }
          )
        )
      }
  }

  private fun assertIgnoresWhitespace(name: String, expected: String) {
    val result = formatter.formatWithDiagnostics(expected)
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
        .that(formatter.format(perturbed))
        .isEqualTo(expected)
    }
  }

  companion object {
    private const val INPUT_SUFFIX = ".input.kt"
    private const val EXPECTED_SUFFIX = ".expected.kt"
    private const val PERTURBATIONS = 10
    private val formatter = KotlinFormatter()

    @JvmStatic
    @AfterAll
    fun tearDown() {
      formatter.close()
    }
  }
}
