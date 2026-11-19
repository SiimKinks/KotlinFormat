package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Path
import kotlin.io.path.Path

class EnablementTest {
  @Test
  fun `formats Kotlin sources and scripts as the mode says`() {
    val cases = mapOf(
      "automatic, config file applies" to Case(
        fileName = "Main.kt",
        mode = FormattingMode.AUTOMATIC,
        configFormats = true
      ),
      "automatic, no config file" to Case(
        fileName = "Main.kt",
        mode = FormattingMode.AUTOMATIC,
        configFormats = null
      ),
      "automatic, script with config file" to Case(
        fileName = "build.gradle.kts",
        mode = FormattingMode.AUTOMATIC,
        configFormats = true
      ),
      "automatic, config file excludes it" to Case(
        fileName = "Main.kt",
        mode = FormattingMode.AUTOMATIC,
        configFormats = false
      ),
      "always, no config file" to Case(
        fileName = "Main.kt",
        mode = FormattingMode.ALWAYS,
        configFormats = null
      ),
      "always, script" to Case(
        fileName = "build.gradle.kts",
        mode = FormattingMode.ALWAYS,
        configFormats = null
      ),
      "always, config file excludes it" to Case(
        fileName = "Main.kt",
        mode = FormattingMode.ALWAYS,
        configFormats = false
      ),
      "never, config file applies" to Case(
        fileName = "Main.kt",
        mode = FormattingMode.NEVER,
        configFormats = true
      ),
      "always, Java file" to Case(
        fileName = "Main.java",
        mode = FormattingMode.ALWAYS,
        configFormats = true
      ),
      "always, .kt.txt file" to Case(
        fileName = "Main.kt.txt",
        mode = FormattingMode.ALWAYS,
        configFormats = true
      ),
      "always, file named kt" to Case(
        fileName = "kt",
        mode = FormattingMode.ALWAYS,
        configFormats = true
      )
    )

    assertThat(
      cases.mapValues { (_, case) ->
        isEnabledFor(
          fileName = case.fileName,
          mode = case.mode,
          configFormats = case::configFormats
        )
      }
    )
    .isEqualTo(
      mapOf(
        "automatic, config file applies" to true,
        "automatic, no config file" to false,
        "automatic, script with config file" to true,
        "automatic, config file excludes it" to false,
        "always, no config file" to true,
        "always, script" to true,
        "always, config file excludes it" to false,
        "never, config file applies" to false,
        "always, Java file" to false,
        "always, .kt.txt file" to false,
        "always, file named kt" to false
      )
    )
  }

  @Test
  fun `finds the nearest config file up to the repository root`() {
    val cases = mapOf(
      "in the directory" to Lookup(
        entries = setOf("/repo/.git/", "/repo/src/.kotlinformat"),
        directory = "/repo/src"
      ),
      "in a parent" to Lookup(
        entries = setOf("/repo/.git/", "/repo/.kotlinformat"),
        directory = "/repo/src/main/kotlin"
      ),
      "next to .git at the repository root" to Lookup(
        entries = setOf("/repo/.git/", "/repo/.kotlinformat"),
        directory = "/repo"
      ),
      "above the repository root" to Lookup(
        entries = setOf("/work/.kotlinformat", "/work/repo/.git/"),
        directory = "/work/repo/src"
      ),
      "above a repository root marked by a .git file" to Lookup(
        entries = setOf("/work/.kotlinformat", "/work/repo/.git"),
        directory = "/work/repo/src"
      ),
      "directory named .kotlinformat" to Lookup(
        entries = setOf("/repo/.git/", "/repo/.kotlinformat/"),
        directory = "/repo/src"
      ),
      "none in the repository" to Lookup(
        entries = setOf("/repo/.git/"),
        directory = "/repo/src"
      ),
      "outside a repository, up to the file system root" to Lookup(
        entries = setOf("/.kotlinformat"),
        directory = "/work/project/src"
      ),
      "outside a repository, none" to Lookup(
        entries = emptySet(),
        directory = "/work/project/src"
      )
    )

    assertThat(
      cases.mapValues { (_, lookup) ->
        findConfigFile(
          directory = Path(lookup.directory),
          parent = Path::getParent,
          configFile = { "${it.resolve(".kotlinformat")}".takeIf(lookup.entries::contains) },
          isRepositoryRoot = { directory ->
            val git = directory.resolve(".git")
            "$git" in lookup.entries || "$git/" in lookup.entries
          }
        )
      }
    )
    .isEqualTo(
      mapOf(
        "in the directory" to "/repo/src/.kotlinformat",
        "in a parent" to "/repo/.kotlinformat",
        "next to .git at the repository root" to "/repo/.kotlinformat",
        "above the repository root" to null,
        "above a repository root marked by a .git file" to null,
        "directory named .kotlinformat" to null,
        "none in the repository" to null,
        "outside a repository, up to the file system root" to "/.kotlinformat",
        "outside a repository, none" to null
      )
    )
  }

  private class Case(
    val fileName: String,
    val mode: FormattingMode,
    val configFormats: Boolean?
  )

  private class Lookup(
    val entries: Set<String>,
    val directory: String
  )
}
