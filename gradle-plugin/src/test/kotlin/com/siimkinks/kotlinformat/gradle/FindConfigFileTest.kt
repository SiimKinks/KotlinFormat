package com.siimkinks.kotlinformat.gradle

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FindConfigFileTest {
  @TempDir
  lateinit var root: File

  @Test
  fun `the config file is the nearest one up to the repository root`() {
    listOf(
      "outer/.git",
      "outer/inner/.git",
      "outer/inner/deep/src",
      "outer/plain/src",
      "outer/plain/.kotlinformat"
    )
    .forEach {
      File(root, it).mkdirs()
    }
    listOf("outer", "outer/inner/deep").forEach {
      File(root, "$it/.kotlinformat")
        .writeText("\n")
    }
    val found = mapOf(
      "outer" to "outer/.kotlinformat",
      "outer/plain/src" to "outer/.kotlinformat",
      "outer/inner" to null,
      "outer/inner/deep/src" to "outer/inner/deep/.kotlinformat"
    )

    assertThat(
      found.mapValues { (directory, _) ->
        findConfigFile(File(root, directory))
      }
    )
    .isEqualTo(
      found.mapValues { (_, file) ->
        file?.let {
          File(root, it)
        }
      }
    )
  }
}
