package com.siimkinks.kotlinformat.cli

import com.siimkinks.kotlinformat.ConfigFile
import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.FormatException
import com.siimkinks.kotlinformat.InvalidConfigException
import com.siimkinks.kotlinformat.KotlinFormatter
import java.io.File
import java.io.InputStream
import java.io.PrintStream
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

private const val USAGE = """Usage: kotlinformat [--check] <path>...
       kotlinformat [--stdin-name <path>] -     (format stdin to stdout)

Formats .kt and .kts files in place. Directories are searched recursively, skipping hidden and build directories.
  --check               Do not write files. List files that need formatting and exit with status 1 if there are any.
  --stdin-name <path>   Format stdin as the file at <path>, which need not exist: a .kts path is formatted as a
                        script, the config file for that path applies, and if it excludes the file, stdin is printed
                        unchanged. Errors name this path.
  --version             Print the formatter version.
  --help                Print this message.

Options come from the nearest .kotlinformat file in a file's directory or its parents, looking no further up than the
root of the Git repository. Files it excludes are skipped, also when a path names them. Without --stdin-name, stdin is
formatted as a .kt file with the config file for the current directory. Without a config file, the defaults apply.

Exit status: 0 on success, 1 when --check finds files that need formatting, 2 on any error."""

private const val WORKER_STACK_SIZE = 16L * 1024 * 1024

public fun main(args: Array<String>) {
  val cli = Cli(
    workingDirectory = File("").absoluteFile,
    input = System.`in`,
    out = System.out,
    err = System.err
  )
  val status = try {
    cli.run(args.toList())
  } catch (e: Throwable) {
    System.err.println("kotlinformat: internal error: $e")
    2
  }
  exitProcess(status)
}

internal class Cli(
  private val workingDirectory: File,
  private val input: InputStream,
  private val out: PrintStream,
  private val err: PrintStream
) {
  fun run(args: List<String>): Int {
    val arguments = Arguments.parse(args)
    return when {
      args == listOf("--version") -> {
        out.println("kotlinformat ${KotlinFormatter.VERSION}")
        0
      }
      args == listOf("--help") -> {
        out.println(USAGE)
        0
      }
      arguments == null -> {
        err.println(USAGE)
        2
      }
      else -> try {
        when {
          arguments.stdin -> formatStdin(arguments.stdinName)
          else -> formatFiles(
            paths = arguments.paths,
            check = arguments.check
          )
        }
      } catch (e: UnusableConfig) {
        err.println(e.message)
        2
      }
    }
  }

  private fun formatStdin(name: String?): Int {
    val source = input
      .bufferedReader()
      .readText()
    val config = when (name) {
      null -> Configs().configIn(workingDirectory)
      else -> Configs().configFor(workingDirectory.resolve(name))
    }
    if (config == null) {
      out.print(source)
      return 0
    }
    val outcome = Workers(count = 1).use { workers ->
      workers
        .submit { formatters ->
          formatters.format(
            source = source,
            config = config,
            isScript = name?.endsWith(".kts") == true
          )
        }
        .get()
    }
    return when (outcome) {
      is Outcome.Formatted -> {
        out.print(outcome.output)
        0
      }
      is Outcome.Failed -> {
        err.println("${name ?: "<stdin>"}:${outcome.message}")
        2
      }
    }
  }

  private fun formatFiles(paths: List<String>, check: Boolean): Int {
    val missing = paths.filterNot { File(it).exists() }
    if (missing.isNotEmpty()) {
      missing.forEach { err.println("$it: No such file or directory") }
      return 2
    }
    val configs = Configs()
    val files = collectFiles(paths).mapNotNull { file -> configs.configFor(file)?.let { file to it } }
    var unformatted = 0
    var failed = 0
    Workers(count = minOf(Runtime.getRuntime().availableProcessors(), files.size)).use { workers ->
      val outcomes = files.map { (file, config) ->
        workers.submit { formatters ->
          formatFile(
            formatters = formatters,
            file = file,
            config = config,
            check = check
          )
        }
      }
      files.zip(outcomes) { (file, _), outcome ->
        when (val result = outcome.get()) {
          is Outcome.Failed -> {
            err.println("${file.path}:${result.message}")
            failed++
          }
          is Outcome.Formatted -> if (result.changed) {
            unformatted++
            if (check) out.println(file.path)
          }
        }
      }
    }
    if (check && unformatted > 0) {
      val count = when (unformatted) {
        1 -> "1 file needs"
        else -> "$unformatted files need"
      }
      err.println("$count formatting. To fix, run: kotlinformat ${paths.joinToString(" ")}")
    }
    return when {
      failed > 0 -> 2
      check && unformatted > 0 -> 1
      else -> 0
    }
  }

  private fun formatFile(
    formatters: Formatters,
    file: File,
    config: FormatConfig,
    check: Boolean
  ): Outcome {
    val source = try {
      file.readText()
    } catch (e: Exception) {
      return Outcome.Failed(" Cannot read the file: ${e.message ?: e}")
    }
    val outcome = formatters.format(
      source = source,
      config = config,
      isScript = file.extension == "kts"
    )
    if (outcome !is Outcome.Formatted || !outcome.changed || check) return outcome
    return try {
      file.writeText(outcome.output)
      outcome
    } catch (e: Exception) {
      Outcome.Failed(" Cannot write the file: ${e.message ?: e}")
    }
  }
}

private class Arguments(
  val check: Boolean,
  val stdinName: String?,
  val paths: List<String>
) {
  val stdin = paths == listOf("-")

  companion object {
    fun parse(args: List<String>): Arguments? {
      var check = false
      var stdinName: String? = null
      val paths = mutableListOf<String>()
      val remaining = args.iterator()
      while (remaining.hasNext()) {
        when (val arg = remaining.next()) {
          "--check" -> check = true
          "--stdin-name" -> stdinName = remaining
            .takeIf { it.hasNext() }
            ?.next()
            ?.takeIf(String::isNotEmpty)
            ?: return null
          else -> when {
            arg.startsWith("--") -> return null
            else -> paths += arg
          }
        }
      }
      val arguments = Arguments(
        check = check,
        stdinName = stdinName,
        paths = paths
      )
      return arguments.takeIf { paths.isNotEmpty() && (stdinName == null || it.stdin) }
    }
  }
}

private sealed interface Outcome {
  class Formatted(
    val output: String,
    val changed: Boolean
  ) : Outcome

  class Failed(val message: String) : Outcome
}

private class UnusableConfig(message: String) : RuntimeException(message)

private class Configs {
  private val files = HashMap<File, ConfigFile>()
  private val found = HashMap<File, File?>()

  fun configIn(directory: File): FormatConfig = when (val file = find(directory)) {
    null -> FormatConfig()
    else -> load(file).config
  }

  fun configFor(source: File): FormatConfig? {
    val location = source.absoluteFile.normalize()
    val file = find(location.parentFile) ?: return FormatConfig()
    val config = load(file)
    val path = location
      .relativeTo(file.parentFile)
      .invariantSeparatorsPath
    return config.config.takeIf { config.formats(path) }
  }

  private fun find(directory: File): File? = when (directory) {
    in found -> found[directory]
    else -> ConfigFile.find(directory).also { found[directory] = it }
  }

  private fun load(file: File): ConfigFile = files.getOrPut(file) {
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

private class Workers(count: Int) : AutoCloseable {
  private val all = ConcurrentLinkedQueue<Formatters>()
  private val formatters = ThreadLocal.withInitial { Formatters().also(all::add) }
  private val executor = Executors.newFixedThreadPool(count.coerceAtLeast(1)) { task ->
    Thread(null, task, "kotlinformat", WORKER_STACK_SIZE)
  }

  fun submit(task: (Formatters) -> Outcome): Future<Outcome> = executor.submit(
    Callable {
      try {
        task(formatters.get())
      } catch (e: Throwable) {
        Outcome.Failed(" Internal formatter error, file left unchanged: $e")
      }
    }
  )

  override fun close() {
    executor.shutdownNow()
    executor.awaitTermination(Long.MAX_VALUE, TimeUnit.DAYS)
    all.forEach(Formatters::close)
  }
}

private class Formatters : AutoCloseable {
  private val formatters = HashMap<FormatConfig, KotlinFormatter>()

  fun format(
    source: String,
    config: FormatConfig,
    isScript: Boolean
  ): Outcome = try {
    val output = formatters
      .getOrPut(config) { KotlinFormatter(config) }
      .format(
        source = source,
        isScript = isScript
      )
    Outcome.Formatted(
      output = output,
      changed = output != source
    )
  } catch (e: FormatException) {
    Outcome.Failed(e.message.orEmpty())
  } catch (e: Throwable) {
    formatters.remove(config)?.close()
    Outcome.Failed(" Internal formatter error, file left unchanged: $e")
  }

  override fun close() {
    formatters.values.forEach(KotlinFormatter::close)
  }
}

private fun collectFiles(paths: List<String>): List<File> = paths
  .map(::File)
  .flatMap { root ->
    root
      .walkTopDown()
      .onEnter { it == root || !it.name.startsWith(".") && it.name != "build" }
      .filter { it.extension in kotlinExtensions && it.isFile }
      .toList()
  }
  .distinct()
  .sortedBy(File::getPath)

private val kotlinExtensions = setOf("kt", "kts")
