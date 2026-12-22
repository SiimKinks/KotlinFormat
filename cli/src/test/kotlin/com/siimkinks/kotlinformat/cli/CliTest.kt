package com.siimkinks.kotlinformat.cli

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.KotlinFormatter
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.nio.file.Files

class CliTest {
  @TempDir
  lateinit var root: File

  @TempDir
  lateinit var cacheDirectory: File

  private var defaultCacheDirectory: File? = null

  @BeforeEach
  fun `make the directory a repository so that no config file above it applies`() {
    File(root, ".git")
      .mkdir()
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

    assertThat(
      listOf(
        result,
        file.readText(),
        formatted.readText()
      )
    )
    .isEqualTo(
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
    val files = listOf(
      "src/A.kt",
      "vendor/src/B.kt",
      "src/c.input.kt",
      "build.gradle.kts",
      "src/d.main.kts"
    )
    .map {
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

    val result = run("-", stdin = UNFORMATTED)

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
  fun `a config file found after formatting has started still stops the run before any file is written`() {
    val files = (0 until 64).map { index ->
      write(
        path = "a/F$index.kt",
        text = UNFORMATTED
      )
    }
    write(
      path = "b/.kotlinformat",
      text = "indent = none\n"
    )
    write(
      path = "b/B.kt",
      text = UNFORMATTED
    )

    val result = run(File(root, "a").path, File(root, "b").path)

    assertThat(
      listOf(result) +
          files
            .map(File::readText)
            .distinct()
    )
    .isEqualTo(
      listOf(
        Result(
          exitCode = 2,
          out = "",
          err = "${File(root, "b/.kotlinformat").path}:1: `indent` must be a positive number, not `none`\n"
        ),
        UNFORMATTED
      )
    )
  }

  @Test
  fun `of several config files that cannot be used, the one for the first file in path order is reported`() {
    listOf("a", "b").forEach {
      write(
        path = "$it/.kotlinformat",
        text = "version = 0.0.1\n"
      )
      write(
        path = "$it/A.kt",
        text = UNFORMATTED
      )
    }

    val result = run(File(root, "b").path, File(root, "a").path)

    assertThat(result).isEqualTo(
      Result(
        exitCode = 2,
        out = "",
        err = "${File(root, "a/.kotlinformat").path}: requires kotlinformat 0.0.1, " +
            "but this is kotlinformat ${KotlinFormatter.VERSION}\n"
      )
    )
  }

  @Test
  fun `a config file that cannot be read is reported like one that cannot be used`() {
    write(
      path = "a/.kotlinformat",
      text = "version = 0.0.1\n"
    )
    write(
      path = "b/.kotlinformat",
      text = ""
    )
    listOf("a", "b").forEach {
      write(
        path = "$it/A.kt",
        text = UNFORMATTED
      )
    }
    val unreadable = File(root, "b/.kotlinformat")
    unreadable.setReadable(false)

    val results = listOf(listOf("b", "a"), listOf("b")).map { directories ->
      val result = run(
        *directories
          .map {
            File(root, it).path
          }
          .toTypedArray()
      )
      result.copy(err = result.err.substringBefore(": "))
    }

    assertThat(results).isEqualTo(
      listOf("a", "b").map {
        Result(
          exitCode = 2,
          out = "",
          err = File(root, "$it/.kotlinformat").path
        )
      }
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

    assertThat(run("--check", root.path).exitCode)
      .isEqualTo(0)
  }

  @Test
  fun `files that do not parse are left unchanged with a warning and the other files are still formatted`() {
    val broken = listOf("A.kt", "C.kt").map {
      write(
        path = it,
        text = "fun f( {\n}\n"
      )
    }
    val file = write(
      path = "B.kt",
      text = UNFORMATTED
    )
    val warnings = broken.joinToString("") { "$it:1:7: warning: Expecting ')'\n" } +
        "2 files do not parse as Kotlin ${KotlinFormatter.KOTLIN_VERSION} and were left unchanged. " +
        "If newer syntax is the reason, a newer kotlinformat may read it.\n"

    val results = listOf(
      run("--check", root.path),
      run(root.path),
      run("--check", root.path)
    )

    assertThat(results + broken.map(File::readText) + file.readText()).isEqualTo(
      listOf(
        Result(
          exitCode = 1,
          out = "$file\n",
          err = "${warnings}1 file needs formatting. To fix, run: kotlinformat ${root.path}\n"
        ),
        Result(
          exitCode = 0,
          out = "",
          err = warnings
        ),
        Result(
          exitCode = 0,
          out = "",
          err = warnings
        ),
        "fun f( {\n}\n",
        "fun f( {\n}\n",
        FORMATTED
      )
    )
  }

  @Test
  fun `an internal error is reported per file and the other files are still formatted`() {
    val broken = write(
      path = "A.kt",
      text = DEEPLY_NESTED
    )
    val file = write(
      path = "B.kt",
      text = UNFORMATTED
    )

    val result = run(root.path, workerStackSize = SHALLOW_STACK)

    assertThat(
      listOf(
        result.exitCode,
        result.err,
        file.readText(),
        broken.readText()
      )
    )
    .isEqualTo(
      listOf(
        2,
        "${broken.path}: Internal formatter error, file left unchanged: java.lang.StackOverflowError\n",
        FORMATTED,
        DEEPLY_NESTED
      )
    )
  }

  @Test
  fun `check exits with an error, not with unformatted files, when a file fails`() {
    val broken = write(
      path = "A.kt",
      text = DEEPLY_NESTED
    )
    val file = write(
      path = "B.kt",
      text = UNFORMATTED
    )

    assertThat(
      run("--check", root.path, workerStackSize = SHALLOW_STACK)
    )
    .isEqualTo(
      Result(
        exitCode = 2,
        out = "${file.path}\n",
        err = "${broken.path}: Internal formatter error, file left unchanged: java.lang.StackOverflowError\n" +
            "1 file needs formatting. To fix, run: kotlinformat ${root.path}\n"
      )
    )
  }

  @Test
  fun `results are reported in path order whatever order the files finish in`() {
    val files = (0 until 24).map { index ->
      write(
        path = "src/F${index.toString().padStart(2, '0')}.kt",
        text = when (index % 3) {
          0 -> "fun f( {\n}\n"
          1 -> UNFORMATTED
          else -> FORMATTED
        }
      )
    }

    val result = run("--check", root.path)

    assertThat(result).isEqualTo(
      Result(
        exitCode = 1,
        out = files
          .filterIndexed { index, _ -> index % 3 == 1 }
          .joinToString("") { "${it.path}\n" },
        err = files
              .filterIndexed { index, _ -> index % 3 == 0 }
              .joinToString("") { "${it.path}:1:7: warning: Expecting ')'\n" } +
            "8 files do not parse as Kotlin ${KotlinFormatter.KOTLIN_VERSION} and were left unchanged. " +
            "If newer syntax is the reason, a newer kotlinformat may read it.\n" +
            "8 files need formatting. To fix, run: kotlinformat ${root.path}\n"
      )
    )
  }

  @Test
  fun `each file is reported once, in path order, whatever order the paths name it in`() {
    val files = listOf("a/A.kt", "b/B.kt").map {
      write(
        path = it,
        text = UNFORMATTED
      )
    }

    val result = run(
      "--check",
      File(root, "b").path,
      files[1].path,
      root.path,
      files[0].path
    )

    assertThat(result.out).isEqualTo(
      listOf(files[0], files[1])
        .joinToString("") { "${it.path}\n" }
    )
  }

  @Test
  fun `directories are searched for Kotlin files, skipping hidden and build directories unless a path names them`() {
    val files = listOf(
      "src/A.kt",
      "src/B.kts",
      "src/C.java",
      "src/d.kt/E.kt",
      "src/build/F.kt",
      "src/.hidden/G.kt",
      ".github/H.kt",
      "build.gradle.kts",
      ".I.kt"
    )
    .associateWith {
      write(
        path = it,
        text = UNFORMATTED
      )
    }

    val result = run("--check", root.path, File(root, "src/build").path)

    assertThat(result.out).isEqualTo(
      listOf(
        ".I.kt",
        "build.gradle.kts",
        "src/A.kt",
        "src/B.kts",
        "src/build/F.kt",
        "src/d.kt/E.kt"
      )
      .joinToString("") { "${files.getValue(it).path}\n" }
    )
  }

  @Test
  fun `linked directories are searched, except a link back to a directory being searched`() {
    val file = write(
      path = "src/A.kt",
      text = UNFORMATTED
    )
    Files.createSymbolicLink(
      File(root, "linked")
        .toPath(),
      File(root, "src")
        .toPath()
    )
    Files.createSymbolicLink(
      File(root, "src/loop")
        .toPath(),
      root.toPath()
    )

    val result = run("--check", root.path)

    assertThat(result.out)
      .isEqualTo("${File(root, "linked/A.kt").path}\n${file.path}\n")
  }

  @Test
  fun `stdin with a name is formatted as that file`() {
    write(
      path = "sub/.kotlinformat",
      text = "spaceAroundRanges = false\nexclude = vendor\n"
    )
    val script = "val   range = 0..9\nprintln(range)\n"
    val cases = mapOf(
      "script" to run("--stdin-name", "sub/build.gradle.kts", "-", stdin = script),
      "not a script" to run("--stdin-name", "sub/A.kt", "-", stdin = script),
      "excluded" to run("--stdin-name", "sub/vendor/A.kt", "-", stdin = UNFORMATTED),
      "without a config file" to run("--stdin-name", "A.kt", "-", stdin = UNFORMATTED)
    )

    assertThat(cases).isEqualTo(
      mapOf(
        "script" to Result(
          exitCode = 0,
          out = "val range = 0..9\n\nprintln(range)\n",
          err = ""
        ),
        "not a script" to Result(
          exitCode = 2,
          out = "",
          err = "sub/A.kt:2:1: Expecting a top level declaration\n"
        ),
        "excluded" to Result(
          exitCode = 0,
          out = UNFORMATTED,
          err = ""
        ),
        "without a config file" to Result(
          exitCode = 0,
          out = FORMATTED,
          err = ""
        )
      )
    )
  }

  @Test
  fun `stdin with the name of a script that is not formatted is printed unchanged`() {
    write(
      path = ".kotlinformat",
      text = "formatScripts = false\n"
    )

    assertThat(
      run("--stdin-name", "build.gradle.kts", "-", stdin = UNFORMATTED)
    )
    .isEqualTo(
      Result(
        exitCode = 0,
        out = UNFORMATTED,
        err = ""
      )
    )
  }

  @Test
  fun `a cached run reports and writes what an uncached run does, cold and warm`() {
    val inputs = mapOf(
      ".kotlinformat" to "exclude = vendor\n",
      "src/A.kt" to UNFORMATTED,
      "src/B.kt" to FORMATTED,
      "src/C.kt" to "fun f( {\n}\n",
      "vendor/D.kt" to UNFORMATTED,
      "build.gradle.kts" to "val   range = 0..9\nprintln(range)\n"
    )

    fun results(vararg options: String): List<Any> {
      inputs.forEach { (path, text) ->
        write(
          path = path,
          text = text
        )
      }
      val check = run(*options, "--check", root.path)
      val format = run(*options, root.path)
      return listOf(check, format) +
          inputs.keys.map {
            File(root, it).readText()
          }
    }

    val uncached = results()
    val cached = List(2) {
      results("--cache-dir", cacheDirectory.path)
    }

    assertThat(cached)
      .isEqualTo(List(2) { uncached })
  }

  @Test
  fun `a cached run remembers the files that are formatted, and only those`() {
    write(
      path = "A.kt",
      text = FORMATTED
    )
    write(
      path = "B.kt",
      text = UNFORMATTED
    )
    write(
      path = "C.kt",
      text = DEEPLY_NESTED
    )

    run(
      "--cache-dir",
      cacheDirectory.path,
      "--check",
      root.path,
      workerStackSize = SHALLOW_STACK
    )

    val cache = checkNotNull(ResultCache.open(cacheDirectory))
    assertThat(
      listOf(FORMATTED, UNFORMATTED, DEEPLY_NESTED).map {
        cache.isFormatted(it)
      }
    )
    .isEqualTo(listOf(true, false, false))
  }

  @Test
  fun `a file the cache knows as formatted is not formatted again`() {
    write(
      path = "A.kt",
      text = UNFORMATTED
    )
    val cache = checkNotNull(ResultCache.open(cacheDirectory))
    cache
      .lookup(
        bytes = UNFORMATTED.toByteArray(),
        config = FormatConfig(),
        isScript = false
      )
      .recordFormatted()
    cache.save()

    assertThat(
      run("--cache-dir", cacheDirectory.path, "--check", root.path)
    )
    .isEqualTo(
      Result(
        exitCode = 0,
        out = "",
        err = ""
      )
    )
  }

  @Test
  fun `stdin with a cache prints what it prints without one, cold and warm`() {
    val inputs = listOf(FORMATTED, UNFORMATTED, "fun f( {\n}\n")

    fun results(vararg options: String): List<Result> = inputs.map {
      run(*options, "-", stdin = it)
    }

    val uncached = results()
    val cached = List(2) {
      results("--cache-dir", cacheDirectory.path)
    }

    assertThat(
      cached to checkNotNull(ResultCache.open(cacheDirectory))
        .isFormatted(FORMATTED)
    )
    .isEqualTo(List(2) { uncached } to true)
  }

  @Test
  fun `a cache directory that cannot be used does not change the result`() {
    val blocked = File(cacheDirectory, "file")
    blocked.writeText("")
    write(
      path = "A.kt",
      text = FORMATTED
    )
    write(
      path = "B.kt",
      text = UNFORMATTED
    )

    val cached = run("--cache-dir", blocked.path, "--check", root.path)

    assertThat(cached)
      .isEqualTo(run("--check", root.path))
  }

  @Test
  fun `the user's cache directory is used unless the cache is turned off`() {
    defaultCacheDirectory = cacheDirectory
    write(
      path = "A.kt",
      text = FORMATTED
    )

    run("--no-cache", "--check", root.path)
    val withoutCache = cacheDirectory
      .list()
      .orEmpty()
      .toList()
    run("--check", root.path)

    assertThat(
      withoutCache to checkNotNull(ResultCache.open(cacheDirectory))
        .isFormatted(FORMATTED)
    )
    .isEqualTo(emptyList<String>() to true)
  }

  @Test
  fun `arguments that cannot be run print why`() {
    val results = mapOf(
      "version" to run("--version"),
      "no paths" to run("--check"),
      "unknown option" to run("--fix", root.path),
      "missing path" to run(File(root, "missing").path),
      "stdin name without stdin" to run("--stdin-name", "A.kt", root.path),
      "stdin name without a name" to run("-", "--stdin-name"),
      "cache directory without a directory" to run(root.path, "--cache-dir")
    )
    .mapValues { (_, result) ->
      result.copy(
        err = result
          .err
          .lineSequence()
          .first()
      )
    }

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
        ),
        "stdin name without stdin" to Result(
          exitCode = 2,
          out = "",
          err = "Usage: kotlinformat [--check] <path>..."
        ),
        "stdin name without a name" to Result(
          exitCode = 2,
          out = "",
          err = "Usage: kotlinformat [--check] <path>..."
        ),
        "cache directory without a directory" to Result(
          exitCode = 2,
          out = "",
          err = "Usage: kotlinformat [--check] <path>..."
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

  private fun run(
    vararg args: String,
    stdin: String = "",
    workerStackSize: Long = WORKER_STACK_SIZE
  ): Result {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val cli = Cli(
      workingDirectory = root,
      cacheDirectory = defaultCacheDirectory,
      input = stdin.byteInputStream(),
      out = PrintStream(out),
      err = PrintStream(err),
      workerStackSize = workerStackSize
    )
    return Result(
      exitCode = cli.run(args.toList()),
      out = out.toString(),
      err = err.toString()
    )
  }

  private fun ResultCache.isFormatted(
    text: String
  ): Boolean = lookup(
    bytes = text.toByteArray(),
    config = FormatConfig(),
    isScript = false
  )
  .isFormatted

  private data class Result(
    val exitCode: Int,
    val out: String,
    val err: String
  )

  private companion object {
    const val UNFORMATTED = "val   range = 0..9\n"
    const val FORMATTED = "val range = 0 .. 9\n"
    const val TIGHT_RANGES = "val range = 0..9\n"
    val DEEPLY_NESTED = "val x = ${"(".repeat(100_000)}1${")".repeat(100_000)}\n"
    const val SHALLOW_STACK = 1L * 1024 * 1024
  }
}
