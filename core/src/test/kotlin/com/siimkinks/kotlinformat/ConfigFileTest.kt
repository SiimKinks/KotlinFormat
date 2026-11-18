package com.siimkinks.kotlinformat

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.defaultRules
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ConfigFileTest {
  @Test
  fun `every option can be set`() {
    val parsed = ConfigFile.parse(
      """
      |# Project options
      |version = 1.2.3
      |
      |maxLineLength = 100
      |indent = 4
      |continuationIndent = 8
      |namedArgumentsOnSeparateLines = false
      |trailingCommas = true
      |  spaceAroundRanges=false
      |typeInference = EXPRESSIONS
      |explicitApi = false
      |disabledRules = sortImports, expressionBody
      |formatScripts = false
      |exclude = vendor/, **/fixtures/*.input.kt
      |""".trimMargin()
    )

    assertThat(parsed).isEqualTo(
      ConfigFile(
        config = FormatConfig(
          maxLineLength = 100,
          indent = 4,
          continuationIndent = 8,
          namedArgumentsOnSeparateLines = false,
          trailingCommas = true,
          spaceAroundRanges = false,
          typeInference = TypeInference.EXPRESSIONS,
          explicitApi = false,
          disabledRules = setOf("sortImports", "expressionBody")
        ),
        version = "1.2.3",
        formatScripts = false,
        exclude = listOf("vendor", "**/fixtures/*.input.kt")
      )
    )
  }

  @Test
  fun `excluded files and scripts are not formatted`() {
    val config = ConfigFile(
      exclude = listOf(
        "vendor",
        "**/fixtures/*.input.kt",
        "app/**/Gen?.kt",
        "*.kts"
      )
    )
    val paths = listOf(
      "Main.kt",
      "vendor/Lib.kt",
      "vendor/deep/Lib.kt",
      "app/vendor/Lib.kt",
      "vendored/Lib.kt",
      "fixtures/a.input.kt",
      "core/src/fixtures/a.input.kt",
      "core/src/fixtures/a.expected.kt",
      "core/src/fixtures/nested/a.input.kt",
      "app/Gen1.kt",
      "app/src/Gen2.kt",
      "app/src/Gen10.kt",
      "lib/Gen1.kt",
      "build.gradle.kts",
      "app/build.gradle.kts"
    )

    val formatted = mapOf(
      "excludes" to paths.filter(config::formats),
      "no scripts" to paths.filter(ConfigFile(formatScripts = false)::formats),
      "defaults" to paths.filter(ConfigFile()::formats)
    )

    assertThat(formatted).isEqualTo(
      mapOf(
        "excludes" to listOf(
          "Main.kt",
          "app/vendor/Lib.kt",
          "vendored/Lib.kt",
          "core/src/fixtures/a.expected.kt",
          "core/src/fixtures/nested/a.input.kt",
          "app/src/Gen10.kt",
          "lib/Gen1.kt",
          "app/build.gradle.kts"
        ),
        "no scripts" to paths.filterNot { it.endsWith(".kts") },
        "defaults" to paths
      )
    )
  }

  @Test
  fun `options that are not set keep their defaults`() {
    assertThat(ConfigFile.parse("# nothing set\r\ntrailingCommas = true\r\n")).isEqualTo(
      ConfigFile(
        config = FormatConfig(
          trailingCommas = true
        )
      )
    )
  }

  @Test
  fun `lines that are not a known option with a valid value are rejected`() {
    val ruleIds = defaultRules(FormatConfig())
      .joinToString(transform = Rule::id)
    val errors = mapOf(
      "unknown option" to "maxLineLength = 100\nlineLength = 100",
      "no value" to "indent",
      "empty value" to "indent =",
      "no option" to "= 2",
      "set twice" to "indent = 2\n\nindent = 4",
      "not a number" to "maxLineLength = wide",
      "zero" to "indent = 0",
      "comment after value" to "indent = 2 # default",
      "not a boolean" to "trailingCommas = yes",
      "unknown level" to "typeInference = named_calls",
      "unknown rule" to "disabledRules = sortImports, sortimports",
      "absolute exclude" to "exclude = vendor, /vendor",
      "backslash exclude" to "exclude = app\\vendor"
    )
    .mapValues { (_, text) ->
      assertThrows<InvalidConfigException> {
        ConfigFile.parse(text)
      }
      .message
    }

    assertThat(errors).isEqualTo(
      mapOf(
        "unknown option" to "2: Unknown option `lineLength`",
        "no value" to "1: Expected `option = value`, not `indent`",
        "empty value" to "1: Expected `option = value`, not `indent =`",
        "no option" to "1: Expected `option = value`, not `= 2`",
        "set twice" to "3: `indent` is set more than once",
        "not a number" to "1: `maxLineLength` must be a positive number, not `wide`",
        "zero" to "1: `indent` must be a positive number, not `0`",
        "comment after value" to "1: `indent` must be a positive number, not `2 # default`",
        "not a boolean" to "1: `trailingCommas` must be `true` or `false`, not `yes`",
        "unknown level" to "1: `typeInference` must be one of LITERALS, NAMED_CALLS, EXPRESSIONS, not `named_calls`",
        "unknown rule" to "1: Unknown rule `sortimports`. The rules are $ruleIds",
        "absolute exclude" to "1: `exclude` takes paths relative to this file that use `/`, not `/vendor`",
        "backslash exclude" to "1: `exclude` takes paths relative to this file that use `/`, not `app\\vendor`"
      )
    )
  }

  @Test
  fun `the nearest file up to the repository root is found`(
    @TempDir root: File
  ) {
    val repository = File(root, "repository")
    val module = File(repository, "module")
    val sources = File(module, "src/main/kotlin")
    val plain = File(repository, "plain/src")
    listOf(sources, plain, File(repository, ".git"))
      .forEach(File::mkdirs)
    val outside = File(root, ConfigFile.NAME)
    val moduleConfig = File(module, ConfigFile.NAME)
    listOf(outside, moduleConfig)
      .forEach { it.writeText("indent = 4\n") }

    val directories = mapOf(
      "in the directory" to module,
      "in a parent" to sources,
      "outside the repository only" to plain,
      "above the repository" to root
    )
    val remembered = HashMap<File, File?>()

    val found = listOf(
      directories.mapValues { (_, directory) ->
        ConfigFile.find(directory)
      },
      directories.mapValues { (_, directory) ->
        ConfigFile.find(
          directory = directory,
          found = remembered
        )
      }
    )

    val expected = mapOf(
      "in the directory" to moduleConfig,
      "in a parent" to moduleConfig,
      "outside the repository only" to null,
      "above the repository" to outside
    )
    assertThat(found)
      .isEqualTo(listOf(expected, expected))
  }

  @Test
  fun `the formatter has a version`() {
    assertThat(KotlinFormatter.VERSION)
      .matches("""\d+\.\d+\.\d+(-SNAPSHOT)?""")
  }
}
