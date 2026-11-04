package com.siimkinks.kotlinformat

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class KotlinFormatterTest {
  @Test
  fun `syntax errors are reported with position`() {
    val error = assertThrows<FormatException.SyntaxError> { formatter.format("fun f( {\n}\n") }

    assertThat(error.line).isEqualTo(1)
  }

  @Test
  fun `line endings are normalized`() {
    assertThat(formatter.format("val a = 1\r\nval b = 2\r\n")).isEqualTo("val a = 1\nval b = 2\n")
  }

  @Test
  fun `disabled rules do not run`() {
    KotlinFormatter(FormatConfig(disabledRules = setOf("sortImports"))).use { unsorted ->
      assertThat(unsorted.format("import b.B\nimport a.A\n")).isEqualTo("import b.B\nimport a.A\n")
    }
  }

  companion object {
    private val formatter = KotlinFormatter()

    @JvmStatic
    @AfterAll
    fun tearDown() {
      formatter.close()
    }
  }
}
