package com.siimkinks.kotlinformat.gradle

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.ConfigFile
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * The plugin reads `.kotlinformat` files without depending on `core`, which would put the formatter on the build
 * classpath. These tests keep its copy in agreement with `ConfigFile`.
 */
class ConfigFileAgreementTest {
  @TempDir
  lateinit var root: File

  @Test
  fun `the required version is the one ConfigFile reads`() {
    val configs = mapOf(
      "no version" to "maxLineLength = 100\n",
      "plain" to "version = 1.2.3\n",
      "spacing" to "# options\n  version=9.9.9  \nmaxLineLength = 100\n",
      "after other options" to "maxLineLength = 100\ndisabledRules = sortImports\nversion = 1.0.0-SNAPSHOT\n",
      "commented out" to "# version = 1.0.0\nmaxLineLength = 100\n",
      "Windows line endings" to "maxLineLength = 100\r\nversion = 2.0.0\r\n",
      "empty" to ""
    )

    assertThat(
      configs.mapValues {
        requiredVersion(it.value)
      }
    )
    .isEqualTo(
      configs.mapValues {
        ConfigFile
          .parse(it.value)
          .version
      }
    )
  }

  @Test
  fun `the config file is the one ConfigFile finds`() {
    listOf(
      "outer/.git",
      "outer/inner/.git",
      "outer/inner/deep/src",
      "outer/plain/src",
      "nested/a/b"
    )
    .forEach {
      File(root, it)
        .mkdirs()
    }
    listOf("outer", "outer/inner/deep", "nested", "nested/a").forEach {
      File(root, "$it/${ConfigFile.NAME}")
        .writeText("\n")
    }
    val directories = listOf(
      "outer",
      "outer/plain/src",
      "outer/inner",
      "outer/inner/deep/src",
      "nested/a/b",
      "nested"
    )
    .associateWith {
      File(root, it)
    }

    assertThat(
      directories.mapValues {
        findConfigFile(it.value)
      }
    )
    .isEqualTo(
      directories.mapValues {
        ConfigFile.find(it.value)
      }
    )
  }
}
