package com.siimkinks.kotlinformat.cli

import com.siimkinks.kotlinformat.ConfigFile
import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.FormatException
import com.siimkinks.kotlinformat.InvalidConfigException
import com.siimkinks.kotlinformat.KotlinFormatter
import java.io.File
import java.io.InputStream
import java.io.PrintStream
import kotlin.system.exitProcess

private const val USAGE = """Usage: kotlinformat [--check] <path>...
       kotlinformat -              (format stdin to stdout)

Formats .kt and .kts files in place. Directories are searched recursively, skipping hidden and build directories.
  --check     Do not write files. List files that need formatting and exit with status 1 if there are any.
  --version   Print the formatter version.
  --help      Print this message.

Options come from the nearest .kotlinformat file in a file's directory or its parents, looking no further up than the
root of the Git repository. Files it excludes are skipped, also when a path names them. Stdin uses the one for the
current directory. Without a file, the defaults apply."""

public fun main(args: Array<String>) {
  val cli = Cli(
    workingDirectory = File("").absoluteFile,
    input = System.`in`,
    out = System.out,
    err = System.err
  )
  exitProcess(cli.run(args.toList()))
}

internal class Cli(
  private val workingDirectory: File,
  private val input: InputStream,
  private val out: PrintStream,
  private val err: PrintStream
) {
  fun run(args: List<String>): Int {
    val check = "--check" in args
    val paths = args - "--check"
    return when {
      args == listOf("--version") -> {
        out.println("kotlinformat ${KotlinFormatter.VERSION}")
        0
      }
      args == listOf("--help") -> {
        out.println(USAGE)
        0
      }
      paths.isEmpty() || paths.any { it.startsWith("--") } -> {
        err.println(USAGE)
        2
      }
      else -> Formatters().use { formatters ->
        try {
          when (paths) {
            listOf("-") -> formatStdin(formatters)
            else -> formatFiles(
              formatters = formatters,
              paths = paths,
              check = check
            )
          }
        } catch (e: UnusableConfig) {
          err.println(e.message)
          2
        }
      }
    }
  }

  private fun formatStdin(formatters: Formatters): Int = try {
    val formatter = formatters.formatterFor(formatters.configIn(workingDirectory))
    val source = input
      .bufferedReader()
      .readText()
    out.print(formatter.format(source))
    0
  } catch (e: FormatException) {
    err.println("<stdin>:${e.message}")
    2
  }

  private fun formatFiles(
    formatters: Formatters,
    paths: List<String>,
    check: Boolean
  ): Int {
    val missing = paths.filterNot { File(it).exists() }
    if (missing.isNotEmpty()) {
      missing.forEach { err.println("$it: No such file or directory") }
      return 2
    }
    val configs = collectFiles(paths).mapNotNull { file -> formatters.configFor(file)?.let { file to it } }
    var unformatted = 0
    var failed = 0
    for ((file, config) in configs) {
      val source = file.readText()
      val formatted = try {
        formatters
          .formatterFor(config)
          .format(
            source = source,
            isScript = file.extension == "kts"
          )
      } catch (e: FormatException) {
        err.println("${file.path}:${e.message}")
        failed++
        continue
      }
      if (formatted == source) continue
      unformatted++
      when {
        check -> out.println(file.path)
        else -> file.writeText(formatted)
      }
    }
    if (check && unformatted > 0) {
      val files = when (unformatted) {
        1 -> "1 file needs"
        else -> "$unformatted files need"
      }
      err.println("$files formatting. To fix, run: kotlinformat ${paths.joinToString(" ")}")
    }
    return when {
      failed > 0 -> 2
      check && unformatted > 0 -> 1
      else -> 0
    }
  }
}

private class UnusableConfig(message: String) : RuntimeException(message)

private class Formatters : AutoCloseable {
  private val configs = HashMap<File, ConfigFile>()
  private val formatters = HashMap<FormatConfig, KotlinFormatter>()

  fun configIn(directory: File): FormatConfig = when (val file = ConfigFile.find(directory)) {
    null -> FormatConfig()
    else -> load(file).config
  }

  fun configFor(source: File): FormatConfig? {
    val location = source.absoluteFile.normalize()
    val file = ConfigFile.find(location.parentFile) ?: return FormatConfig()
    val config = load(file)
    val path = location
      .relativeTo(file.parentFile)
      .invariantSeparatorsPath
    return config.config.takeIf { config.formats(path) }
  }

  fun formatterFor(config: FormatConfig): KotlinFormatter = formatters.getOrPut(config) { KotlinFormatter(config) }

  override fun close() {
    formatters.values.forEach(KotlinFormatter::close)
  }

  private fun load(file: File): ConfigFile = configs.getOrPut(file) {
    val parsed = try {
      ConfigFile.parse(file.readText())
    } catch (e: InvalidConfigException) {
      throw UnusableConfig("${file.path}:${e.message}")
    }
    if (parsed.version != null && parsed.version != KotlinFormatter.VERSION) {
      throw UnusableConfig(
        "${file.path}: requires kotlinformat ${parsed.version}, but this is kotlinformat ${KotlinFormatter.VERSION}"
      )
    }
    parsed
  }
}

private fun collectFiles(paths: List<String>): List<File> = paths
  .map(::File)
  .flatMap { root ->
    root
      .walkTopDown()
      .onEnter { it == root || !it.name.startsWith(".") && it.name != "build" }
      .filter { it.isFile && it.extension in setOf("kt", "kts") }
      .toList()
  }
  .distinct()
  .sortedBy(File::getPath)
