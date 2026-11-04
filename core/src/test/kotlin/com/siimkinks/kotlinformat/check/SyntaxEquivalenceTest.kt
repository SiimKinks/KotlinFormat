package com.siimkinks.kotlinformat.check

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.parse.KotlinParser
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test

class SyntaxEquivalenceTest {
  @Test
  fun `whitespace differences are equivalent`() {
    val difference = SyntaxEquivalence.firstDifference(
      expected = parser.parse("fun f() = a +\n  b\n"),
      actual = parser.parse("fun f() =\n    a + b")
    )

    assertThat(difference).isNull()
  }

  @Test
  fun `line break that splits an expression into two statements is detected`() {
    val difference = SyntaxEquivalence.firstDifference(
      expected = parser.parse("fun f() {\n  a +\n  b\n}\n"),
      actual = parser.parse("fun f() {\n  a\n  + b\n}\n")
    )

    assertThat(difference).isNotNull()
  }

  companion object {
    private val parser = KotlinParser()

    @JvmStatic
    @AfterAll
    fun tearDown() {
      parser.close()
    }
  }
}
