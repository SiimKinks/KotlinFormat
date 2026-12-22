package com.siimkinks.kotlinformat.cli

import com.siimkinks.kotlinformat.ConfigFile
import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.FormatException
import com.siimkinks.kotlinformat.InvalidConfigException
import com.siimkinks.kotlinformat.KotlinFormatter
import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.PrintStream
import java.nio.file.FileVisitOption
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.Callable
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.io.path.extension
import kotlin.io.path.name
import kotlin.system.exitProcess

private const val USAGE = """Usage: kotlinformat [--check] <path>...
       kotlinformat [--stdin-name <path>] -     (format stdin to stdout)

Formats .kt and .kts files in place. Directories are searched recursively, skipping hidden and build directories.
  --check               Do not write files. List files that need formatting and exit with status 1 if there are any.
  --stdin-name <path>   Format stdin as the file at <path>, which need not exist: a .kts path is formatted as a
                        script, the config file for that path applies, and if it excludes the file, stdin is printed
                        unchanged. Errors name this path.
  --cache-dir <dir>     Keep the cache of files known to be formatted in <dir> instead of the user's cache directory.
  --no-cache            Format every file, without reading or writing the cache.
  --version             Print the formatter version.
  --help                Print this message.

Options come from the nearest .kotlinformat file in a file's directory or its parents, looking no further up than the
root of the Git repository. Files it excludes are skipped, also when a path names them. Without --stdin-name, stdin is
formatted as a .kt file with the config file for the current directory. Without a config file, the defaults apply.

Files that don't parse, because of a syntax error or syntax newer than the formatter knows, are left unchanged with a
warning. Stdin that doesn't parse is an error.

Exit status: 0 on success, 1 when --check finds files that need formatting, 2 on any error."""

internal const val WORKER_STACK_SIZE = 16L * 1024 * 1024

public fun main(args: Array<String>) {
  val err = utf8(FileDescriptor.err)
  val cli = Cli(
    workingDirectory = File("").absoluteFile,
    cacheDirectory = ResultCache.defaultDirectory(),
    input = System.`in`,
    out = utf8(FileDescriptor.out),
    err = err
  )
  val status = try {
    cli.run(args.toList())
  } catch (e: Throwable) {
    err.println("kotlinformat: internal error: $e")
    2
  }
  exitProcess(status)
}

private fun utf8(descriptor: FileDescriptor) = PrintStream(FileOutputStream(descriptor), true, Charsets.UTF_8)

internal class Cli(
  private val workingDirectory: File,
  private val cacheDirectory: File?,
  private val input: InputStream,
  private val out: PrintStream,
  private val err: PrintStream,
  private val workerStackSize: Long = WORKER_STACK_SIZE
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
        val cache = openCache(arguments)
        when {
          arguments.stdin -> formatStdin(
            name = arguments.stdinName,
            cache = cache
          )
          else -> formatFiles(
            paths = arguments.paths,
            check = arguments.check,
            cache = cache
          )
        }
      } catch (e: UnusableConfig) {
        err.println(e.message)
        2
      }
    }
  }

  private fun openCache(arguments: Arguments): ResultCache? {
    if (!arguments.cache) return null
    val directory = when (val path = arguments.cacheDirectory) {
      null -> cacheDirectory
      else -> workingDirectory.resolve(path)
    }
    return directory?.let(ResultCache::open)
  }

  private fun formatStdin(
    name: String?,
    cache: ResultCache?
  ): Int {
    val bytes = input.readBytes()
    val source = decode(bytes)
    val config = when (name) {
      null -> Configs()
        .configIn(workingDirectory)
      else -> Configs()
        .configFor(workingDirectory.resolve(name))
    }
    if (config == null) {
      out.print(source)
      return 0
    }
    val isScript = name?.endsWith(".kts") == true
    val lookup = cache?.lookup(
      bytes = bytes,
      config = config,
      isScript = isScript
    )
    if (lookup?.isFormatted == true) {
      out.print(source)
      return 0
    }
    val outcome = Workers(
      count = 1,
      stackSize = workerStackSize
    )
    .use { workers ->
      workers
        .submit { formatters ->
          formatters.format(
            source = source,
            config = config,
            isScript = isScript
          )
        }
        .get()
    }
    return when (outcome) {
      is Outcome.Formatted -> {
        if (!outcome.changed) {
          lookup?.recordFormatted()
          cache?.save()
        }
        out.print(outcome.output)
        0
      }
      is Outcome.Unparseable -> {
        err.println("${name ?: "<stdin>"}:${outcome.line}:${outcome.column}: ${outcome.description}")
        2
      }
      is Outcome.Failed -> {
        err.println("${name ?: "<stdin>"}:${outcome.message}")
        2
      }
      Outcome.Unchanged -> {
        out.print(source)
        0
      }
    }
  }

  private fun formatFiles(
    paths: List<String>,
    check: Boolean,
    cache: ResultCache?
  ): Int {
    val missing = paths.filterNot {
      File(it).exists()
    }
    if (missing.isNotEmpty()) {
      missing.forEach {
        err.println("$it: No such file or directory")
      }
      return 2
    }
    var unformatted = 0
    var unparseable = 0
    var failed = 0
    Workers(
      count = Runtime
        .getRuntime()
        .availableProcessors(),
      stackSize = workerStackSize
    )
    .use { workers ->
      val collected = CompletableFuture<Boolean>()
      try {
        val outcomes = submitFiles(
          paths = paths,
          check = check,
          cache = cache,
          workers = workers,
          collected = collected
        )
        collected.complete(true)
        outcomes.forEach { (file, outcome) ->
          val result = when (val done = outcome.get()) {
            is Outcome.Formatted if done.unwritten -> write(
              file = file,
              outcome = done
            )
            else -> done
          }
          when (result) {
            is Outcome.Unparseable -> {
              err.println("${file.path}:${result.line}:${result.column}: warning: ${result.description}")
              unparseable++
            }
            is Outcome.Failed -> {
              err.println("${file.path}:${result.message}")
              failed++
            }
            is Outcome.Formatted -> if (result.changed) {
              unformatted++
              if (check) out.println(file.path)
            }
            Outcome.Unchanged -> Unit
          }
        }
      } finally {
        collected.complete(false)
      }
    }
    cache?.save()
    if (unparseable > 0) {
      val count = when (unparseable) {
        1 -> "1 file does not parse as Kotlin ${KotlinFormatter.KOTLIN_VERSION} and was"
        else -> "$unparseable files do not parse as Kotlin ${KotlinFormatter.KOTLIN_VERSION} and were"
      }
      err.println("$count left unchanged. If newer syntax is the reason, a newer kotlinformat may read it.")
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

  private fun submitFiles(
    paths: List<String>,
    check: Boolean,
    cache: ResultCache?,
    workers: Workers,
    collected: CompletableFuture<Boolean>
  ): List<Pair<File, Future<Outcome>>> {
    val configs = Configs()
    val seen = HashSet<File>()
    val outcomes = mutableListOf<Pair<File, Future<Outcome>>>()
    var unusable: Pair<String, UnusableConfig>? = null

    fun submit(file: File) {
      val config = try {
        configs.configFor(file)
      } catch (e: UnusableConfig) {
        if (unusable?.let { file.path < it.first } != false) {
          unusable = file.path to e
        }
        null
      }
      if (config == null || unusable != null) return
      outcomes += file to workers.submit(file.path) { formatters ->
        formatFile(
          formatters = formatters,
          file = file,
          config = config,
          check = check,
          cache = cache,
          collected = collected
        )
      }
    }
    paths.forEach { path ->
      walkKotlinFiles(File(path)) { file ->
        if (seen.add(file)) submit(file)
      }
    }
    unusable?.let {
      throw it.second
    }
    return outcomes.sortedBy { it.first.path }
  }

  private fun formatFile(
    formatters: Formatters,
    file: File,
    config: FormatConfig,
    check: Boolean,
    cache: ResultCache?,
    collected: CompletableFuture<Boolean>
  ): Outcome {
    val bytes = try {
      file.readBytes()
    } catch (e: Exception) {
      return Outcome.Failed(" Cannot read the file: ${e.message ?: e}")
    }
    val isScript = file.extension == "kts"
    val lookup = cache?.lookup(
      bytes = bytes,
      config = config,
      isScript = isScript
    )
    if (lookup?.isFormatted == true) return Outcome.Unchanged
    val outcome = formatters.format(
      source = decode(bytes),
      config = config,
      isScript = isScript
    )
    if (outcome is Outcome.Formatted && !outcome.changed) {
      lookup?.recordFormatted()
    }
    if (outcome !is Outcome.Formatted || !outcome.changed || check) {
      return outcome
    }
    return when (collected.getNow(null)) {
      true -> write(
        file = file,
        outcome = outcome
      )
      false -> outcome
      null -> Outcome.Formatted(
        output = outcome.output,
        changed = true,
        unwritten = true
      )
    }
  }

  private fun write(
    file: File,
    outcome: Outcome.Formatted
  ): Outcome = try {
    file.writeText(outcome.output)
    outcome
  } catch (e: Exception) {
    Outcome.Failed(" Cannot write the file: ${e.message ?: e}")
  }
}

private class Arguments(
  val check: Boolean,
  val stdinName: String?,
  val cache: Boolean,
  val cacheDirectory: String?,
  val paths: List<String>
) {
  val stdin = paths == listOf("-")

  companion object {
    fun parse(args: List<String>): Arguments? {
      var check = false
      var stdinName: String? = null
      var cache = true
      var cacheDirectory: String? = null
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
          "--no-cache" -> cache = false
          "--cache-dir" -> cacheDirectory = remaining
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
        cache = cache,
        cacheDirectory = cacheDirectory,
        paths = paths
      )
      return arguments.takeIf { paths.isNotEmpty() && (stdinName == null || it.stdin) }
    }
  }
}

private sealed interface Outcome {
  class Formatted(
    val output: String,
    val changed: Boolean,
    val unwritten: Boolean = false
  ) : Outcome

  class Unparseable(
    val line: Int,
    val column: Int,
    val description: String
  ) : Outcome

  class Failed(val message: String) : Outcome

  data object Unchanged : Outcome
}

private class UnusableConfig(message: String) : RuntimeException(message)

private class Configs {
  private val files = HashMap<File, Result<ConfigFile>>()
  private val found = HashMap<File, File?>()
  private val directories = HashMap<File?, SourceDirectory>()

  fun configIn(
    directory: File
  ): FormatConfig = when (val file = find(directory)) {
    null -> FormatConfig()
    else -> load(file).config
  }

  fun configFor(source: File): FormatConfig? {
    val directory = directories.getOrPut(source.parentFile) {
      sourceDirectory(
        source
          .absoluteFile
          .normalize()
          .parentFile
      )
    }
    val config = directory.config ?: return FormatConfig()
    return config.config.takeIf {
      config.formats(directory.prefix + source.name)
    }
  }

  private fun sourceDirectory(location: File): SourceDirectory {
    val file = find(location)
      ?: return SourceDirectory(
        config = null,
        prefix = ""
      )
    val path = location
      .relativeTo(file.parentFile)
      .invariantSeparatorsPath
    return SourceDirectory(
      config = load(file),
      prefix = when (path) {
        "" -> ""
        else -> "$path/"
      }
    )
  }

  private fun find(directory: File): File? = ConfigFile.find(
    directory = directory,
    found = found
  )

  private fun load(file: File): ConfigFile = files
    .getOrPut(file) {
      try {
        Result.success(parse(file))
      } catch (e: UnusableConfig) {
        Result.failure(e)
      }
    }
    .getOrThrow()

  private fun parse(file: File): ConfigFile {
    val text = try {
      file.readText()
    } catch (e: IOException) {
      throw UnusableConfig("${file.path}: Cannot read the config file: ${e.message ?: e}")
    }
    val parsed = try {
      ConfigFile.parse(text)
    } catch (e: InvalidConfigException) {
      throw UnusableConfig("${file.path}:${e.message}")
    }
    if (
      parsed.version != null &&
      parsed.version != KotlinFormatter.VERSION
    ) {
      throw UnusableConfig(
        "${file.path}: requires kotlinformat ${parsed.version}, but this is kotlinformat ${KotlinFormatter.VERSION}"
      )
    }
    return parsed
  }
}

private class SourceDirectory(
  val config: ConfigFile?,
  val prefix: String
)

private class Workers(count: Int, stackSize: Long) : AutoCloseable {
  private val formatters = Formatters()

  private val executor = ThreadPoolExecutor(
    count,
    count,
    0,
    TimeUnit.MILLISECONDS,
    PriorityBlockingQueue()
  ) { task ->
    Thread(null, task, "kotlinformat", stackSize)
  }

  fun submit(
    path: String = "",
    task: (Formatters) -> Outcome
  ): Future<Outcome> = Task(path) {
    try {
      task(formatters)
    } catch (e: Throwable) {
      Outcome.Failed(" Internal formatter error, file left unchanged: $e")
    }
  }
  .also(executor::execute)

  override fun close() {
    executor.shutdownNow()
    executor.awaitTermination(Long.MAX_VALUE, TimeUnit.DAYS)
  }
}

private class Task(
  private val path: String,
  work: Callable<Outcome>
) : FutureTask<Outcome>(work),
    Comparable<Task> {
  override fun compareTo(other: Task): Int = path.compareTo(other.path)
}

private class Formatters {
  private val formatters = ConcurrentHashMap<FormatConfig, KotlinFormatter>()

  fun format(
    source: String,
    config: FormatConfig,
    isScript: Boolean
  ): Outcome = try {
    val output = formatters
      .computeIfAbsent(config, ::KotlinFormatter)
      .format(
        source = source,
        isScript = isScript
      )
    Outcome.Formatted(
      output = output,
      changed = output != source
    )
  } catch (e: FormatException.SyntaxError) {
    Outcome.Unparseable(
      line = e.line,
      column = e.column,
      description = e.description
    )
  } catch (e: FormatException) {
    Outcome.Failed(e.message.orEmpty())
  } catch (e: Throwable) {
    Outcome.Failed(" Internal formatter error, file left unchanged: $e")
  }
}

private fun walkKotlinFiles(
  root: File,
  visit: (File) -> Unit
) {
  val start = root.toPath()
  Files.walkFileTree(
    start,
    setOf(FileVisitOption.FOLLOW_LINKS),
    Int.MAX_VALUE,
    object : SimpleFileVisitor<Path>() {
      override fun preVisitDirectory(
        dir: Path,
        attrs: BasicFileAttributes
      ): FileVisitResult {
        val name = dir.name
        return when {
          dir != start &&
              (name.startsWith(".") || name == "build") -> FileVisitResult.SKIP_SUBTREE
          else -> FileVisitResult.CONTINUE
        }
      }

      override fun visitFile(
        file: Path,
        attrs: BasicFileAttributes
      ): FileVisitResult {
        if (attrs.isRegularFile && file.extension in kotlinExtensions) {
          visit(file.toFile())
        }
        return FileVisitResult.CONTINUE
      }

      override fun visitFileFailed(
        file: Path,
        exc: IOException
      ): FileVisitResult = FileVisitResult.CONTINUE

      override fun postVisitDirectory(
        dir: Path,
        exc: IOException?
      ): FileVisitResult = FileVisitResult.CONTINUE
    }
  )
}

private val kotlinExtensions = setOf("kt", "kts")

private fun decode(bytes: ByteArray): String = bytes
  .inputStream()
  .reader()
  .readText()
