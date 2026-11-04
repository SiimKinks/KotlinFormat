package com.siimkinks.kotlinformat

import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import java.io.File

/**
 * Each `fixtures/<name>.input.kt` must format to `fixtures/<name>.expected.kt`, and the expected file must be a fixed
 * point of the formatter.
 */
class FixtureTest {
  @TestFactory
  fun fixtures(): List<DynamicTest> {
    val directory = File(checkNotNull(javaClass.getResource("/fixtures")).toURI())
    return directory
      .listFiles { file -> file.name.endsWith(INPUT_SUFFIX) }
      .orEmpty()
      .sortedBy(File::getName)
      .map { input ->
        val name = input.name.removeSuffix(INPUT_SUFFIX)
        DynamicTest.dynamicTest(name) {
          val expected = File(directory, "$name$EXPECTED_SUFFIX").readText()

          assertWithMessage("formatted output")
            .that(formatter.format(input.readText()))
            .isEqualTo(expected)
          assertWithMessage("idempotence")
            .that(formatter.format(expected))
            .isEqualTo(expected)
        }
      }
  }

  companion object {
    private const val INPUT_SUFFIX = ".input.kt"
    private const val EXPECTED_SUFFIX = ".expected.kt"
    private val formatter = KotlinFormatter()

    @JvmStatic
    @AfterAll
    fun tearDown() {
      formatter.close()
    }
  }
}
