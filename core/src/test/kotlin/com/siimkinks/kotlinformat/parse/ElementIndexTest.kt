package com.siimkinks.kotlinformat.parse

import com.google.common.truth.Truth.assertThat
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test

class ElementIndexTest {
  @Test
  fun `elements of a type are listed in tree order across classes, with or without indexing while parsing`() {
    val source = "class A {\n  fun f() = run { val p = 1 }\n  val q = 2\n}\n\nfun g() {\n  fun h() {}\n}\n"

    val names = listOf(false, true).associate { indexed ->
      val file = parser.parse(
        source = source,
        indexed = indexed
      )
      "indexed: $indexed" to listOf(
        file.elementsOfType<KtDeclaration>()
          .map { it.name },
        file.elementsOfType<KtNamedFunction>()
          .map { it.name },
        file.elementsOfType<KtLambdaExpression>()
          .map { it.text }
      )
    }

    val expected = listOf(
      listOf("A", "f", "<anonymous>", "p", "q", "g", "h"),
      listOf("f", "g", "h"),
      listOf("{ val p = 1 }")
    )
    assertThat(names).isEqualTo(
      mapOf("indexed: false" to expected, "indexed: true" to expected)
    )
  }

  companion object {
    private val parser = KotlinParser()

    @JvmStatic
    @AfterAll
    fun close() {
      parser.close()
    }
  }
}
