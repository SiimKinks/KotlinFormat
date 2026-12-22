package com.siimkinks.kotlinformat.gradle

import com.google.common.truth.Truth.assertThat
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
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
      text = PLUGIN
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
      .messages()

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
      text = "plugins { id 'base' }\n$PLUGIN"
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
      text = "${PLUGIN}tasks.register('compile', Copy) { from 'src'; into 'build/classes' }\n"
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
    val configFiles = mapOf(
      "invalid option" to "indent = none\n",
      "another formatter version" to "version = 9.9.9\n"
    )

    val errors = configFiles.mapValues { (_, config) ->
      write(
        path = ".kotlinformat",
        text = config
      )
      listOf("kotlinformat", "kotlinformatCheck").map { task ->
        runner(task)
          .buildAndFail()
          .messages()
          .substringAfter("Execution failed for task ':$task'")
          .substringAfter("\n> ")
          .substringBefore("\n")
          .substringAfterLast('/')
      }
    }

    assertThat(errors).isEqualTo(
      mapOf(
        "invalid option" to ".kotlinformat:1: `indent` must be a positive number, not `none`",
        "another formatter version" to
            ".kotlinformat: requires kotlinformat 9.9.9, but this is kotlinformat ${System.getProperty("kotlinformat.version")}"
      )
      .mapValues {
        listOf(it.value, it.value)
      }
    )
  }

  @Test
  fun `the bundled formatter runs unless the build names another command`() {
    write(
      path = "A.kt",
      text = FORMATTED
    )
    val command = unpackBundledFormatter(
      File(root, "command")
        .apply(File::mkdir)
    )
    val unpacked = File(root, "build/tmp/kotlinformatCheck/${command.name}")
    val executable = "-Pkotlinformat.executable=command/${command.name}"
    val steps = LinkedHashMap<String, Any>()

    fun check(vararg arguments: String): Map<String, Any> {
      unpacked.delete()
      val outcomes = runner("kotlinformatCheck", *arguments)
        .build()
        .outcomes()
      return outcomes + ("unpacked" to unpacked.exists())
    }

    steps["bundled"] = check()
    steps["bundled again"] = check()
    steps["another command"] = check(executable)
    steps["another command again"] = check(executable)

    assertThat(steps).isEqualTo(
      mapOf(
        "bundled" to mapOf(":kotlinformatCheck" to "SUCCESS", "unpacked" to true),
        "bundled again" to mapOf(":kotlinformatCheck" to "UP_TO_DATE", "unpacked" to false),
        "another command" to mapOf(":kotlinformatCheck" to "SUCCESS", "unpacked" to false),
        "another command again" to mapOf(":kotlinformatCheck" to "UP_TO_DATE", "unpacked" to false)
      )
    )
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
        .messages()
        .lines()
        .filter { "A.kt" in it || "not parse" in it || "To fix" in it }
        .map { it.substringBefore(" as Kotlin") }
    }

    val expected = listOf(
      "./A.kt:1:8: warning: unexpected syntax",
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
      .map { it.substringBefore('-') }
    assertThat(cached)
      .isEqualTo(listOf("rust"))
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

  private fun BuildResult.messages(): String = output
    .replace("\r\n", "\n")
    .replace('\\', '/')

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
  }
}
