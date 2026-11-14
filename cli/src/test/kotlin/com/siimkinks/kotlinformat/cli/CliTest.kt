package com.siimkinks.kotlinformat.cli

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.KotlinFormatter
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream

class CliTest {
  @TempDir
  lateinit var root: File

  @BeforeEach
  fun `make the directory a repository so that no config file above it applies`() {
    File(root, ".git").mkdir()
  }

  @Test
  fun `formats files in place`() {
    val file = write(
      path = "src/A.kt",
      text = UNFORMATTED
    )
    val formatted = write(
      path = "src/B.kt",
      text = FORMATTED
    )

    val result = run(root.path)

    assertThat(listOf(result, file.readText(), formatted.readText())).isEqualTo(
      listOf(
        Result(
          exitCode = 0,
          out = "",
          err = ""
        ),
        FORMATTED,
        FORMATTED
      )
    )
  }

  @Test
  fun `check lists files that need formatting and says how to fix them`() {
    val file = write(
      path = "src/A.kt",
      text = UNFORMATTED
    )
    write(
      path = "src/B.kt",
      text = FORMATTED
    )

    val result = run("--check", root.path)

    assertThat(result to file.readText()).isEqualTo(
      Result(
        exitCode = 1,
        out = "${file.path}\n",
        err = "1 file needs formatting. To fix, run: kotlinformat ${root.path}\n"
      ) to UNFORMATTED
    )
  }

  @Test
  fun `check passes when every file is formatted`() {
    write(
      path = "src/A.kt",
      text = FORMATTED
    )

    assertThat(run("--check", root.path)).isEqualTo(
      Result(
        exitCode = 0,
        out = "",
        err = ""
      )
    )
  }

  @Test
  fun `each file uses the nearest config file`() {
    write(
      path = ".kotlinformat",
      text = "spaceAroundRanges = false\n"
    )
    write(
      path = "nested/.kotlinformat",
      text = "# defaults\n"
    )
    val files = listOf("A.kt", "deep/src/B.kt", "nested/src/C.kt").map {
      write(
        path = it,
        text = UNFORMATTED
      )
    }

    val result = run(root.path)

    assertThat(listOf(result.exitCode) + files.map(File::readText))
      .isEqualTo(listOf(0, TIGHT_RANGES, TIGHT_RANGES, FORMATTED))
  }

  @Test
  fun `files the config file excludes are skipped even when a path names them`() {
    write(
      path = ".kotlinformat",
      text = "formatScripts = false\nexclude = vendor, **/*.input.kt\n"
    )
    val files = listOf("src/A.kt", "vendor/src/B.kt", "src/c.input.kt", "build.gradle.kts", "src/d.main.kts").map {
      write(
        path = it,
        text = UNFORMATTED
      )
    }

    val result = run("--check", root.path, files[1].path, files[3].path)

    assertThat(result).isEqualTo(
      Result(
        exitCode = 1,
        out = "${files[0].path}\n",
        err = "1 file needs formatting. To fix, run: kotlinformat ${root.path} ${files[1].path} ${files[3].path}\n"
      )
    )
  }

  @Test
  fun `stdin uses the config file for the working directory`() {
    write(
      path = ".kotlinformat",
      text = "spaceAroundRanges = false\n"
    )

    val result = run(
      "-",
      stdin = UNFORMATTED
    )

    assertThat(result).isEqualTo(
      Result(
        exitCode = 0,
        out = TIGHT_RANGES,
        err = ""
      )
    )
  }

  @Test
  fun `a config file that cannot be used stops the run before any file is written`() {
    val file = write(
      path = "a/A.kt",
      text = UNFORMATTED
    )
    val cases = mapOf(
      "invalid" to "indent = 2\nindent = none\n",
      "other version" to "version = 0.0.1\n"
    )

    val results = cases.mapValues { (_, text) ->
      write(
        path = "b/.kotlinformat",
        text = text
      )
      write(
        path = "b/B.kt",
        text = UNFORMATTED
      )
      run(root.path) to file.readText()
    }

    val config = File(root, "b/.kotlinformat").path
    assertThat(results).isEqualTo(
      mapOf(
        "invalid" to (
          Result(
            exitCode = 2,
            out = "",
            err = "$config:2: `indent` is set more than once\n"
          ) to UNFORMATTED
        ),
        "other version" to (
          Result(
            exitCode = 2,
            out = "",
            err = "$config: requires kotlinformat 0.0.1, but this is kotlinformat ${KotlinFormatter.VERSION}\n"
          ) to UNFORMATTED
        )
      )
    )
  }

  @Test
  fun `the required version is accepted when it is this version`() {
    write(
      path = ".kotlinformat",
      text = "version = ${KotlinFormatter.VERSION}\n"
    )
    write(
      path = "A.kt",
      text = FORMATTED
    )

    assertThat(run("--check", root.path).exitCode).isEqualTo(0)
  }

  @Test
  fun `syntax errors are reported per file and the other files are still formatted`() {
    val broken = write(
      path = "A.kt",
      text = "fun f( {\n}\n"
    )
    val file = write(
      path = "B.kt",
      text = UNFORMATTED
    )

    val result = run(root.path)

    assertThat(Triple(result.exitCode, result.err.substringBefore(": "), file.readText()))
      .isEqualTo(Triple(2, "${broken.path}:1:7", FORMATTED))
  }

  @Test
  fun `arguments that cannot be run print why`() {
    val results = mapOf(
      "version" to run("--version"),
      "no paths" to run("--check"),
      "unknown option" to run("--fix", root.path),
      "missing path" to run(File(root, "missing").path)
    )
      .mapValues { (_, result) -> result.copy(err = result.err.lineSequence().first()) }

    assertThat(results).isEqualTo(
      mapOf(
        "version" to Result(
          exitCode = 0,
          out = "kotlinformat ${KotlinFormatter.VERSION}\n",
          err = ""
        ),
        "no paths" to Result(
          exitCode = 2,
          out = "",
          err = "Usage: kotlinformat [--check] <path>..."
        ),
        "unknown option" to Result(
          exitCode = 2,
          out = "",
          err = "Usage: kotlinformat [--check] <path>..."
        ),
        "missing path" to Result(
          exitCode = 2,
          out = "",
          err = "${File(root, "missing").path}: No such file or directory"
        )
      )
    )
  }

  private fun write(path: String, text: String): File {
    val file = File(root, path)
    file.parentFile.mkdirs()
    file.writeText(text)
    return file
  }

  private fun run(vararg args: String, stdin: String = ""): Result {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val cli = Cli(
      workingDirectory = root,
      input = stdin.byteInputStream(),
      out = PrintStream(out),
      err = PrintStream(err)
    )
    return Result(
      exitCode = cli.run(args.toList()),
      out = out.toString(),
      err = err.toString()
    )
  }

  private data class Result(
    val exitCode: Int,
    val out: String,
    val err: String
  )

  private companion object {
    const val UNFORMATTED = "val   range = 0..9\n"
    const val FORMATTED = "val range = 0 .. 9\n"
    const val TIGHT_RANGES = "val range = 0..9\n"
  }
}
