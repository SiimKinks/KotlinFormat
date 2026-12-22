package com.siimkinks.kotlinformat.cli

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream

/**
 * Runs the native executable in the `kotlinformat.native` system property on every fixture input and on a file of
 * rarely used syntax, each also with a syntax error added, and compares what it prints, returns and writes with the
 * command line on the JVM. The compiler's PSI parser reads the files with errors, and a syntax element whose class is
 * missing from the reflection metadata fails there. Run with `./gradlew :cli:nativeImageTest`.
 */
@Tag("native")
@EnabledIfSystemProperty(
  named = "kotlinformat.native",
  matches = ".+"
)
class NativeImageTest {
  @TempDir
  lateinit var root: File

  @Test
  fun `the native executable reports and writes what the command line on the JVM does`() {
    val executable = System.getProperty("kotlinformat.native")
    val runs = mapOf(
      "jvm" to ::runOnJvm,
      "native" to { args ->
        runProcess(listOf(executable) + args)
      }
    )
    .mapValues { (_, run) ->
      writeInputs()
      val check = run(listOf("--no-cache", "--check", root.path))
      val format = run(listOf("--no-cache", root.path))
      val files = root
        .walkTopDown()
        .filter(File::isFile)
        .associate {
          it.relativeTo(root)
            .path to it.readText()
        }
      Triple(check, format, files)
    }

    assertThat(runs["native"])
      .isEqualTo(runs["jvm"])
  }

  private fun writeInputs() {
    root.deleteRecursively()
    File(root, ".git")
      .mkdirs()
    val fixtures = File(System.getProperty("kotlinformat.fixtures"))
      .listFiles()
      .orEmpty()
    fixtures
      .filter { ".input." in it.name }
      .forEach { input ->
        val name = input.name.substringBefore(".input.")
        val directory = File(root, name)
        directory.mkdirs()
        val source = input.readText()
        File(directory, "Input.${input.extension}")
          .writeText(source)
        File(directory, "Broken.${input.extension}")
          .writeText(source + SYNTAX_ERROR)
        fixtures
          .firstOrNull { it.name == "$name.kotlinformat" }
          ?.copyTo(File(directory, ".kotlinformat"))
      }
    val rare = checkNotNull(javaClass.getResource("/native/rare-constructs.kt.txt"))
      .readText()
    File(root, "Rare.kt")
      .writeText(rare)
    File(root, "BrokenRare.kt")
      .writeText(rare + SYNTAX_ERROR)
  }

  private fun runOnJvm(args: List<String>): Result {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val cli = Cli(
      workingDirectory = root,
      cacheDirectory = null,
      input = "".byteInputStream(),
      out = PrintStream(out),
      err = PrintStream(err)
    )
    return Result(
      exitCode = cli.run(args),
      out = out.toString(),
      err = err.toString()
    )
  }

  private fun runProcess(command: List<String>): Result {
    val out = File(root.parentFile, "${root.name}.out")
    val err = File(root.parentFile, "${root.name}.err")
    val exitCode = ProcessBuilder(command)
      .directory(root)
      .redirectOutput(out)
      .redirectError(err)
      .start()
      .waitFor()
    return Result(
      exitCode = exitCode,
      out = out.readText(),
      err = err.readText()
    )
    .also {
      out.delete()
      err.delete()
    }
  }

  private data class Result(
    val exitCode: Int,
    val out: String,
    val err: String
  )

  private companion object {
    const val SYNTAX_ERROR = "\nval broken = (\n"
  }
}
