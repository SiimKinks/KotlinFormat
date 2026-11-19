package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import java.time.Duration

class ConfigLookupTest : BasePlatformTestCase() {
  override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()

  fun testAutomaticModeFindsTheConfigFileTheFormatterUses() {
    val cases = mapOf(
      "in the file's directory" to Tree(
        entries = listOf(".git/", "src/.kotlinformat"),
        file = "src/Main.kt"
      ),
      "in a parent" to Tree(
        entries = listOf(".git/", ".kotlinformat"),
        file = "src/main/kotlin/Main.kt"
      ),
      "next to .git at the repository root" to Tree(
        entries = listOf(".git/", ".kotlinformat"),
        file = "Main.kt"
      ),
      "above the repository root" to Tree(
        entries = listOf(".git/", ".kotlinformat", "repo/.git/"),
        file = "repo/src/Main.kt"
      ),
      "above a repository root marked by a .git file" to Tree(
        entries = listOf(".git/", ".kotlinformat", "repo/.git"),
        file = "repo/src/Main.kt"
      ),
      "directory named .kotlinformat" to Tree(
        entries = listOf(".git/", "src/.kotlinformat/"),
        file = "src/Main.kt"
      ),
      "none in the repository" to Tree(
        entries = listOf(".git/"),
        file = "src/Main.kt"
      )
    )
    val withConfig = FormatterResult.Formatted("fun main() {\n    println()\n}\n")
    val withoutConfig = FormatterResult.Formatted("fun main() {\n  println()\n}\n")

    assertThat(
      cases
        .entries
        .withIndex()
        .associate { (index, case) ->
          case.key to lookup(
            directory = "case$index",
            tree = case.value
          )
        }
    )
    .isEqualTo(
      mapOf(
        "in the file's directory" to Lookup(
          plugin = true,
          formatter = withConfig
        ),
        "in a parent" to Lookup(
          plugin = true,
          formatter = withConfig
        ),
        "next to .git at the repository root" to Lookup(
          plugin = true,
          formatter = withConfig
        ),
        "above the repository root" to Lookup(
          plugin = false,
          formatter = withoutConfig
        ),
        "above a repository root marked by a .git file" to Lookup(
          plugin = false,
          formatter = withoutConfig
        ),
        "directory named .kotlinformat" to Lookup(
          plugin = false,
          formatter = withoutConfig
        ),
        "none in the repository" to Lookup(
          plugin = false,
          formatter = withoutConfig
        )
      )
    )
  }

  fun testAutomaticModeLeavesTheFilesTheConfigFileExcludesToTheIde() {
    val cases = mapOf(
      "excluded directory" to Excluding(
        config = "exclude = vendor\n",
        file = "vendor/lib/Main.kt"
      ),
      "excluded directory with a slash" to Excluding(
        config = "exclude = build/, vendor/\n",
        file = "vendor/Main.kt"
      ),
      "excluded by a pattern" to Excluding(
        config = "exclude = **/fixtures/*.input.kt\n",
        file = "core/fixtures/a.input.kt"
      ),
      "pattern within a name" to Excluding(
        config = "exclude = src/Gen?.kt\n",
        file = "src/Gen1.kt"
      ),
      "outside the excluded paths" to Excluding(
        config = "exclude = vendor, **/fixtures/*.input.kt\n",
        file = "src/vendor.kt"
      ),
      "script with scripts off" to Excluding(
        config = "formatScripts = false\n",
        file = "build.gradle.kts"
      ),
      "source with scripts off" to Excluding(
        config = "formatScripts = false\n",
        file = "Main.kt"
      ),
      "script with scripts on" to Excluding(
        config = "formatScripts = true\n",
        file = "build.gradle.kts"
      )
    )
    val input = "fun main() {\nprintln()\n}\n"
    val formatted = Lookup(
      plugin = true,
      formatter = FormatterResult.Formatted("fun main() {\n  println()\n}\n")
    )
    val excluded = Lookup(
      plugin = false,
      formatter = FormatterResult.Formatted(input)
    )

    assertThat(
      cases
        .entries
        .withIndex()
        .associate { (index, case) ->
          case.key to lookup(
            directory = "excluding$index",
            tree = Tree(
              entries = listOf(".git/"),
              file = case.value.file
            ),
            config = case.value.config,
            input = input
          )
        }
    )
    .isEqualTo(
      mapOf(
        "excluded directory" to excluded,
        "excluded directory with a slash" to excluded,
        "excluded by a pattern" to excluded,
        "pattern within a name" to excluded,
        "outside the excluded paths" to formatted,
        "script with scripts off" to excluded,
        "source with scripts off" to formatted,
        "script with scripts on" to formatted
      )
    )
  }

  private fun lookup(
    directory: String,
    tree: Tree,
    config: String? = null,
    input: String = "fun main() {\nprintln()\n}\n"
  ): Lookup {
    val files = myFixture.tempDirFixture
    tree.entries.forEach { entry ->
      when {
        entry.endsWith("/") -> files.findOrCreateDir("$directory/${entry.removeSuffix("/")}")
        else -> files.createFile("$directory/$entry", "indent = 4\n")
      }
    }
    config?.let {
      files.createFile("$directory/.kotlinformat", it)
    }
    val file = files.createFile("$directory/${tree.file}", "")
    val run = FormatterRun(
      command = {
        formatterCommand(
          file = file.toNioPath(),
          executable = ""
        )
      },
      input = input,
      timeout = Duration.ofMinutes(1)
    )
    return Lookup(
      plugin = isEnabledFor(
        file = file,
        mode = FormattingMode.AUTOMATIC
      ),
      formatter = run.execute()
    )
  }

  private class Tree(
    val entries: List<String>,
    val file: String
  )

  private class Excluding(
    val config: String,
    val file: String
  )

  private data class Lookup(
    val plugin: Boolean,
    val formatter: FormatterResult
  )
}
