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

    assertThat(difference)
      .isNull()
  }

  @Test
  fun `line break that splits an expression into two statements is detected`() {
    val difference = SyntaxEquivalence.firstDifference(
      expected = parser.parse("fun f() {\n  a +\n  b\n}\n"),
      actual = parser.parse("fun f() {\n  a\n  + b\n}\n")
    )

    assertThat(difference)
      .isNotNull()
  }

  @Test
  fun `braces around a single-statement if branch are equivalent`() {
    val difference = SyntaxEquivalence.firstDifference(
      expected = parser.parse("fun f() {\n  if (a) b() else c()\n}\n"),
      actual = parser.parse("fun f() {\n  if (a) {\n    b()\n  } else {\n    c()\n  }\n}\n")
    )

    assertThat(difference)
      .isNull()
  }

  @Test
  fun `braces around more than one statement are detected`() {
    val difference = SyntaxEquivalence.firstDifference(
      expected = parser.parse("fun f() {\n  if (a) b()\n  c()\n}\n"),
      actual = parser.parse("fun f() {\n  if (a) {\n    b()\n    c()\n  }\n}\n")
    )

    assertThat(difference)
      .isNotNull()
  }

  @Test
  fun `comment moved above its annotation is equivalent`() {
    val difference = SyntaxEquivalence.firstDifference(
      expected = parser.parse("@A // why\nfun f() {}\n"),
      actual = parser.parse("// why\n@A\nfun f() {}\n")
    )

    assertThat(difference)
      .isNull()
  }

  @Test
  fun `changed comment next to an annotation is detected`() {
    val difference = SyntaxEquivalence.firstDifference(
      expected = parser.parse("@A // why\nfun f() {}\n"),
      actual = parser.parse("// because\n@A\nfun f() {}\n")
    )

    assertThat(difference)
      .isNotNull()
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
