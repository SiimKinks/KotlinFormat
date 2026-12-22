package com.siimkinks.kotlinformat.gradle

import com.google.common.truth.Truth.assertThat
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedClass
import org.junit.jupiter.params.provider.ValueSource
import java.io.File

private const val CURRENT_GRADLE = "current"

@ParameterizedClass(name = "Gradle {0}")
@ValueSource(strings = [CURRENT_GRADLE, "9.0.0"])
class KotlinformatPluginTest(private val gradleVersion: String) {
  @TempDir
  lateinit var root: File

  @BeforeEach
  fun `create a project in its own repository`() {
    File(root, ".git")
      .mkdir()
    write(
      path = "settings.gradle",
      text = "rootProject.name = 'sample'\n"
    )
    write(
      path = "build.gradle",
      text = PLUGIN + FORMATTER
    )
  }

  @Test
  fun `check fails with the files that need formatting and the task that fixes them`() {
    val sources = listOf(
      "app/src/A.kt",
      "build.gradle.kts",
      "app/build/generated/C.kt",
      ".idea/D.kt"
    )
    sources.forEach {
      write(
        path = it,
        text = UNFORMATTED
      )
    }
    write(
      path = "app/src/B.kt",
      text = FORMATTED
    )

    val output = runner("kotlinformatCheck")
      .buildAndFail()
      .output

    assertThat(
      listOf(
        read("build/reports/kotlinformat/check.txt"),
        "\napp/src/A.kt\nbuild.gradle.kts\n" in output,
        "> 2 files need formatting. To fix, run: ./gradlew :kotlinformat\n" in output,
        sources.map(::read)
      )
    )
    .isEqualTo(
      listOf(
        "app/src/A.kt\nbuild.gradle.kts\n",
        true,
        true,
        sources.map { UNFORMATTED }
      )
    )
  }

  @Test
  fun `format rewrites files and check runs only when sources or config files change`() {
    val sources = listOf(
      "app/src/A.kt",
      "build.gradle.kts",
      "vendor/B.kt",
      "app/build/generated/C.kt"
    )
    sources.forEach {
      write(
        path = it,
        text = UNFORMATTED
      )
    }
    val steps = LinkedHashMap<String, Any>()

    steps["format and check"] = runner("check", "kotlinformat")
      .build()
      .outcomes()
    steps["formatted"] = sources.map(::read)
    steps["unchanged"] = runner("check")
      .build()
      .outcomes()
    write(
      path = ".kotlinformat",
      text = "spaceAroundRanges = false\nformatScripts = false\nexclude = vendor\n"
    )
    steps["config file added"] = runner("check")
      .buildAndFail()
      .outcomes()
    steps["format with config file"] = runner(
      "kotlinformat",
      "check"
    )
    .build()
    .outcomes()
    steps["formatted with config file"] = sources.map(::read)

    assertThat(steps).isEqualTo(
      mapOf(
        "format and check" to mapOf(
          ":kotlinformat" to "SUCCESS",
          ":kotlinformatCheck" to "SUCCESS",
          ":check" to "SUCCESS"
        ),
        "formatted" to listOf(FORMATTED, FORMATTED, FORMATTED, UNFORMATTED),
        "unchanged" to mapOf(
          ":kotlinformatCheck" to "UP_TO_DATE",
          ":check" to "UP_TO_DATE"
        ),
        "config file added" to mapOf(":kotlinformatCheck" to "FAILED"),
        "format with config file" to mapOf(
          ":kotlinformat" to "SUCCESS",
          ":kotlinformatCheck" to "SUCCESS",
          ":check" to "SUCCESS"
        ),
        "formatted with config file" to listOf(TIGHT_RANGES, FORMATTED, FORMATTED, UNFORMATTED)
      )
    )
  }

  @Test
  fun `check joins an existing check task`() {
    write(
      path = "build.gradle",
      text = "plugins { id 'base' }\n$PLUGIN$FORMATTER"
    )
    write(
      path = "A.kt",
      text = FORMATTED
    )

    val outcomes = runner("check")
      .build()
      .outcomes()

    assertThat(outcomes).isEqualTo(
      mapOf(":kotlinformatCheck" to "SUCCESS", ":check" to "SUCCESS")
    )
  }

  @Test
  fun `a Kotlin build script configures the tasks by their types`() {
    File(root, "build.gradle")
      .delete()
    write(
      path = "build.gradle.kts",
      text = """
        import com.siimkinks.kotlinformat.gradle.KotlinformatCheckTask

        plugins { id("com.siimkinks.kotlinformat") }

        dependencies { "kotlinformat"(files($FORMATTER_FILES)) }

        tasks.withType<KotlinformatCheckTask>().configureEach {
          report.set(layout.buildDirectory.file("formatting.txt"))
        }
      """.trimIndent()
    )
    write(
      path = ".kotlinformat",
      text = "formatScripts = false\n"
    )
    write(
      path = "A.kt",
      text = UNFORMATTED
    )

    runner("kotlinformatCheck")
      .buildAndFail()

    assertThat(read("build/formatting.txt"))
      .isEqualTo("A.kt\n")
  }

  @Test
  fun `the formatter version is the one the config file requires or else the plugin version`() {
    write(
      path = "build.gradle",
      text = "${PLUGIN}repositories { maven { url = uri('repository') } }\n"
    )
    write(
      path = "A.kt",
      text = FORMATTED
    )
    val configFiles = mapOf(
      "no config file" to null,
      "no required version" to "maxLineLength = 100\n",
      "required version" to "# options\n  version=9.9.9  \nmaxLineLength = 100\n"
    )

    val requested = configFiles.mapValues { (_, config) ->
      if (config != null) {
        write(
          path = ".kotlinformat",
          text = config
        )
      }
      runner("kotlinformatCheck")
        .buildAndFail()
        .output
        .substringAfter("Could not find ")
        .substringBefore(".\n")
    }

    assertThat(requested).isEqualTo(
      mapOf(
        "no config file" to "com.siimkinks.kotlinformat:kotlinformat-cli:$pluginVersion",
        "no required version" to "com.siimkinks.kotlinformat:kotlinformat-cli:$pluginVersion",
        "required version" to "com.siimkinks.kotlinformat:kotlinformat-cli:9.9.9"
      )
    )
  }

  @Test
  fun `check records its result for the content that formatting wrote in the same build`() {
    // Gradle reads this file before any task runs. Without file system watching, only the plugin tells Gradle that
    // it changed.
    val script = "build.gradle.kts"
    write(
      path = script,
      text = UNFORMATTED
    )
    val steps = LinkedHashMap<String, Any>()

    steps["format and check"] = runner(
      "kotlinformat",
      "kotlinformatCheck",
      "--no-watch-fs"
    )
    .build()
    .outcomes()
    steps["unchanged"] = runner("kotlinformatCheck", "--no-watch-fs")
      .build()
      .outcomes()
    write(
      path = script,
      text = UNFORMATTED
    )
    steps["as before formatting"] = runner(
      "kotlinformatCheck",
      "--no-watch-fs"
    )
    .buildAndFail()
    .outcomes()

    assertThat(steps).isEqualTo(
      mapOf(
        "format and check" to mapOf(
          ":kotlinformat" to "SUCCESS",
          ":kotlinformatCheck" to "SUCCESS"
        ),
        "unchanged" to mapOf(":kotlinformatCheck" to "UP_TO_DATE"),
        "as before formatting" to mapOf(":kotlinformatCheck" to "FAILED")
      )
    )
  }

  @Test
  fun `a build can format and compile the same files`() {
    write(
      path = "build.gradle",
      text = "$PLUGIN$FORMATTER\ntasks.register('compile', Copy) { from 'src'; into 'build/classes' }\n"
    )
    write(
      path = "src/A.kt",
      text = UNFORMATTED
    )

    val outcomes = runner(
      "kotlinformat",
      "compile",
      "kotlinformatCheck"
    )
    .build()
    .outcomes()

    assertThat(outcomes).isEqualTo(
      mapOf(
        ":kotlinformat" to "SUCCESS",
        ":compile" to "SUCCESS",
        ":kotlinformatCheck" to "SUCCESS"
      )
    )
  }

  @Test
  fun `errors from the formatter fail the task`() {
    write(
      path = "A.kt",
      text = FORMATTED
    )
    write(
      path = ".kotlinformat",
      text = "indent = none\n"
    )

    val error = runner("kotlinformat")
      .buildAndFail()
      .output
      .substringAfter("Execution failed for task ':kotlinformat'")
      .substringAfter("\n> ")
      .substringBefore("\n")

    assertThat(error.substringAfterLast('/'))
      .isEqualTo(".kotlinformat:1: `indent` must be a positive number, not `none`")
  }

  @Test
  @EnabledIfSystemProperty(
    named = "kotlinformat.testExecutable",
    matches = ".+"
  )
  fun `an executable can format and check without resolving a jar`() {
    val executable = "-Pkotlinformat.executable=" + System.getProperty("kotlinformat.testExecutable")
    val unsupported = "fun example() = ⊛future()\n"
    write(
      path = "build.gradle",
      text = PLUGIN
    )
    write(
      path = "A.kt",
      text = unsupported
    )
    write(
      path = "B.kt",
      text = UNFORMATTED
    )
    val check = runner(executable, "kotlinformatCheck")
      .buildAndFail()
    val format = runner(executable, "kotlinformat")
      .build()
    val verified = runner(executable, "kotlinformatCheck")
      .build()
    assertThat(
      listOf(check, format, verified)
            .map { result ->
              result
                .output
                .lines()
                .count { "A.kt:" in it && "warning:" in it }
            } +
          listOf(read("A.kt"), read("B.kt"))
    )
    .isEqualTo(listOf(1, 1, 1, unsupported, FORMATTED))
  }

  @Test
  fun `files that do not parse are warnings`() {
    write(
      path = "A.kt",
      text = "fun f( {\n}\n"
    )
    write(
      path = "B.kt",
      text = UNFORMATTED
    )

    val warnings = listOf(
      runner("kotlinformatCheck")
        .buildAndFail(),
      runner("kotlinformat")
        .build(),
      runner("kotlinformatCheck")
        .build()
    )
    .map { result ->
      result
        .output
        .lines()
        .filter { "A.kt" in it || "not parse" in it || "To fix" in it }
        .map { it.substringBefore(" as Kotlin") }
    }

    val expected = listOf(
      "./A.kt:1:7: warning: Expecting ')'",
      "1 file does not parse"
    )
    assertThat(warnings).isEqualTo(
      listOf(
        expected + "> 1 file needs formatting. To fix, run: ./gradlew :kotlinformat",
        expected,
        expected
      )
    )
  }

  @Test
  fun `the formatter remembers formatted files in the build directory`() {
    write(
      path = "A.kt",
      text = FORMATTED
    )

    runner("kotlinformatCheck")
      .build()

    val cached = File(root, "build/kotlinformat/cache")
      .list()
      .orEmpty()
      .map { it.substringAfterLast('.') }
    assertThat(cached)
      .isEqualTo(listOf("cache"))
  }

  @Test
  fun `tasks are skipped without Kotlin files and work with the configuration cache`() {
    val steps = LinkedHashMap<String, Any>()

    steps["no sources"] = runner("kotlinformat", "kotlinformatCheck")
      .build()
      .outcomes()
    write(
      path = "A.kt",
      text = FORMATTED
    )
    runner("kotlinformatCheck", "--configuration-cache")
      .build()
    val cached = runner("kotlinformatCheck", "--configuration-cache")
      .build()
    steps["configuration cache"] = "Reusing configuration cache." in cached.output
    steps["cached"] = cached.outcomes()

    assertThat(steps).isEqualTo(
      mapOf(
        "no sources" to mapOf(
          ":kotlinformat" to "SKIPPED",
          ":kotlinformatCheck" to "NO_SOURCE"
        ),
        "configuration cache" to true,
        "cached" to mapOf(":kotlinformatCheck" to "UP_TO_DATE")
      )
    )
  }

  private fun runner(vararg arguments: String): GradleRunner {
    val runner = GradleRunner
      .create()
      .withProjectDir(root)
      .withPluginClasspath()
      .withArguments(
        *arguments,
        "--console=plain",
        "--warning-mode=fail"
      )
    return when (gradleVersion) {
      CURRENT_GRADLE -> runner
      else -> runner.withGradleVersion(gradleVersion)
    }
  }

  private fun BuildResult.outcomes(): Map<String, String> = tasks.associate { it.path to it.outcome.name }

  private fun write(path: String, text: String) {
    val file = File(root, path)
    file.parentFile.mkdirs()
    file.writeText(text)
  }

  private fun read(path: String): String = File(root, path)
    .readText()

  private companion object {
    const val UNFORMATTED = "val   range = 0..9\n"
    const val FORMATTED = "val range = 0 .. 9\n"
    const val TIGHT_RANGES = "val range = 0..9\n"
    const val PLUGIN = "plugins { id 'com.siimkinks.kotlinformat' }\n"

    val FORMATTER_FILES = System
      .getProperty("kotlinformat.classpath")
      .split(File.pathSeparator)
      .joinToString { "\"${it.replace("\\", "\\\\")}\"" }

    val FORMATTER = "dependencies { kotlinformat files($FORMATTER_FILES) }\n"
  }
}
