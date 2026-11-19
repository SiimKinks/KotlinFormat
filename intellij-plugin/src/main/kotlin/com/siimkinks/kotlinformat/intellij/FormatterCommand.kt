package com.siimkinks.kotlinformat.intellij

import com.intellij.ide.plugins.cl.PluginAwareClassLoader
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.util.SystemInfo
import com.intellij.util.EnvironmentUtil
import java.io.File
import java.nio.file.InvalidPathException
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.exists
import kotlin.io.path.isExecutable
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries

internal data class FormatterCommand(
  val commandLine: List<String>,
  val environment: Map<String, String> = emptyMap()
) {
  companion object {
    fun bundled(
      java: Path,
      classpath: List<Path>,
      file: Path
    ): FormatterCommand = FormatterCommand(
      commandLine = listOf(
        java.toString(),
        "-XX:TieredStopAtLevel=1",
        "-Dfile.encoding=UTF-8",
        "-Dstdout.encoding=UTF-8",
        "-Dstderr.encoding=UTF-8",
        "-cp",
        classpath.joinToString(File.pathSeparator),
        "com.siimkinks.kotlinformat.cli.MainKt",
        "--stdin-name",
        file.toString(),
        "-"
      )
    )

    fun external(
      executable: Path,
      file: Path,
      environment: Map<String, String>,
      javaHome: String
    ): FormatterCommand = FormatterCommand(
      commandLine = listOf(
        executable.toString(),
        "--stdin-name",
        file.toString(),
        "-"
      ),
      environment = when {
        environment[JAVA_HOME].isNullOrEmpty() -> mapOf(JAVA_HOME to javaHome)
        else -> emptyMap()
      }
    )
  }
}

internal class FormatterUnavailableException(message: String) : Exception(message)

internal fun formatterCommand(
  file: Path,
  executable: String
): FormatterCommand = when {
  executable.isBlank() -> FormatterCommand.bundled(
    java = Path(
      javaHome(),
      "bin",
      when {
        SystemInfo.isWindows -> "java.exe"
        else -> "java"
      }
    ),
    classpath = bundledClasspath(),
    file = file
  )
  else -> FormatterCommand.external(
    executable = runnableExecutable(executable.trim()),
    file = file,
    environment = EnvironmentUtil.getEnvironmentMap(),
    javaHome = javaHome()
  )
}

internal fun bundledVersion(): String? = (FormatterCommand::class.java.classLoader as? PluginAwareClassLoader)
  ?.pluginDescriptor
  ?.version

private fun javaHome(): String = System.getProperty("java.home")

private fun bundledClasspath(): List<Path> = when (val plugin = pluginDirectory()) {
  null -> throw FormatterUnavailableException("Cannot find the kotlinformat plugin, which bundles the formatter")
  else -> plugin
    .resolve("formatter")
    .listDirectoryEntries("*.jar")
    .sorted()
}

private fun pluginDirectory(): Path? = PathManager
  .getJarForClass(FormatterCommand::class.java)
  ?.parent
  ?.parent

private fun runnableExecutable(path: String): Path {
  val executable = try {
    Path(path)
  } catch (e: InvalidPathException) {
    null
  }
  return when {
    executable == null || !executable.isAbsolute -> unavailable(
      path = path,
      problem = "is not an absolute path"
    )
    !executable.exists() -> unavailable(
      path = path,
      problem = "does not exist"
    )
    !executable.isRegularFile() || !executable.isExecutable() -> unavailable(
      path = path,
      problem = "is not an executable file"
    )
    else -> executable
  }
}

private fun unavailable(path: String, problem: String): Nothing =
    throw FormatterUnavailableException(
      "The kotlinformat executable $path $problem. Change it in Settings | Tools | kotlinformat, or clear it to use the " +
          "bundled formatter."
    )

private const val JAVA_HOME = "JAVA_HOME"
