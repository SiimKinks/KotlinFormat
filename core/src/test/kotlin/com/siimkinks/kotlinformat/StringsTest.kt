package com.siimkinks.kotlinformat

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class StringsTest {
  @Test
  fun `whitespace runs collapse to one space`() {
    val collapsed = mapOf(
      "empty" to "",
      "single spaces" to " a b ",
      "two spaces" to "a  b",
      "tab" to "a\tb",
      "line break and indent" to "a\n  b",
      "vertical tab" to "a\u000Bb",
      "form feed" to "a\u000Cb",
      "carriage return" to "a\rb",
      "mixed run at the edges" to "  a \r\n b\t",
      "no-break space" to "a\u00A0 b"
    )
    .mapValues { it.value.collapseWhitespace() }

    assertThat(collapsed).isEqualTo(
      mapOf(
        "empty" to "",
        "single spaces" to " a b ",
        "two spaces" to "a b",
        "tab" to "a b",
        "line break and indent" to "a b",
        "vertical tab" to "a b",
        "form feed" to "a b",
        "carriage return" to "a b",
        "mixed run at the edges" to " a b ",
        "no-break space" to "a\u00A0 b"
      )
    )
  }
}
