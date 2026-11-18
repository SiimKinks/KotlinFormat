package com.siimkinks.kotlinformat.rewrite

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class TextEditTest {
  @Test
  fun `applies edits regardless of order`() {
    val edits = listOf(
      TextEdit(
        start = 6,
        end = 11,
        replacement = "there"
      ),
      TextEdit(
        start = 0,
        end = 5,
        replacement = "hi"
      )
    )

    assertThat("hello world".applyEdits(edits))
      .isEqualTo("hi there")
  }

  @Test
  fun `rejects overlapping edits`() {
    val edits = listOf(
      TextEdit(
        start = 0,
        end = 5,
        replacement = "a"
      ),
      TextEdit(
        start = 4,
        end = 6,
        replacement = "b"
      )
    )

    assertThrows<IllegalArgumentException> {
      "hello world".applyEdits(edits)
    }
  }
}
