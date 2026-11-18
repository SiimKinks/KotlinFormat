package com.siimkinks.kotlinformat.layout

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class DocPrinterTest {
  private val call = group(
    text("foo("),
    indent(4, softLine, text("first,"), line, text("second")),
    softLine,
    text(")")
  )

  @Test
  fun `group stays flat when it fits`() {
    assertThat(
      DocPrinter(maxWidth = 40)
        .print(call)
    )
    .isEqualTo("foo(first, second)")
  }

  @Test
  fun `group breaks every line when it does not fit`() {
    assertThat(
      DocPrinter(maxWidth = 10)
        .print(call)
    )
    .isEqualTo("foo(\n    first,\n    second\n)")
  }

  @Test
  fun `hard line forces enclosing group to break`() {
    val doc = group(text("a"), line, text("b"), Doc.HardLine, text("c"))

    assertThat(
      DocPrinter(maxWidth = 100)
        .print(doc)
    )
    .isEqualTo("a\nb\nc")
  }

  @Test
  fun `blank lines carry no indentation`() {
    val doc = indent(2, text("a"), blankLine, text("b"))

    assertThat(
      DocPrinter(maxWidth = 100)
        .print(doc)
    )
    .isEqualTo("a\n\n  b")
  }
}
