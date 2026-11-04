package com.siimkinks.kotlinformat.cli

import com.siimkinks.kotlinformat.FormatException
import com.siimkinks.kotlinformat.KotlinFormatter
import java.io.File
import kotlin.system.exitProcess

private const val USAGE = """Usage: kotlinformat [--check] <path>...
       kotlinformat -              (format stdin to stdout)

Formats .kt and .kts files in place. Directories are searched recursively, skipping hidden and build directories.
  --check   Do not write files. List files that need formatting and exit with status 1 if there are any."""

public fun main(args: Array<String>) {
  exitProcess(run(args.toList()))
}

internal fun run(args: List<String>): Int {
  val check = "--check" in args
  val paths = args - "--check"
  if (paths.isEmpty() || paths.any { it.startsWith("--") }) {
    System.err.println(USAGE)
    return 2
  }
  return KotlinFormatter().use { formatter ->
    when (paths) {
      listOf("-") -> formatStdin(formatter)
      else -> formatFiles(
        formatter = formatter,
        files = collectFiles(paths),
        check = check
      )
    }
  }
}

private fun formatStdin(formatter: KotlinFormatter): Int = try {
  print(formatter.format(System.`in`.bufferedReader().readText()))
  0
} catch (e: FormatException) {
  System.err.println("<stdin>:${e.message}")
  2
}

private fun formatFiles(
  formatter: KotlinFormatter,
  files: List<File>,
  check: Boolean
): Int {
  var unformatted = 0
  var failed = 0
  for (file in files) {
    val source = file.readText()
    val formatted = try {
      formatter.format(
        source = source,
        isScript = file.extension == "kts"
      )
    } catch (e: FormatException) {
      System.err.println("${file.path}:${e.message}")
      failed++
      continue
    }
    if (formatted == source) continue
    unformatted++
    when {
      check -> println(file.path)
      else -> file.writeText(formatted)
    }
  }
  return when {
    failed > 0 -> 2
    check && unformatted > 0 -> 1
    else -> 0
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
