package com.siimkinks.kotlinformat.intellij

import com.intellij.ide.plugins.cl.PluginAwareClassLoader
import com.intellij.openapi.application.PathManager
import java.nio.file.InvalidPathException
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.exists
import kotlin.io.path.isExecutable
import kotlin.io.path.isRegularFile

internal class FormatterUnavailableException(message: String) : Exception(message)

internal fun formatterCommand(
  file: Path,
  executable: String
): List<String> {
  val command = when {
    executable.isBlank() -> bundledExecutable(
      pluginDirectory()
        ?: throw FormatterUnavailableException("Cannot find the kotlinformat plugin, which bundles the formatter")
    )
    else -> runnableExecutable(executable.trim())
  }
  return listOf(command.toString(), "--stdin-name", file.toString(), "-")
}

internal fun bundledVersion(): String? = (ProjectSettings::class.java.classLoader as? PluginAwareClassLoader)
  ?.pluginDescriptor
  ?.version

internal fun platform(
  system: String,
  architecture: String
): String {
  val name = when {
    system.startsWith("Mac") -> "macos"
    system.startsWith("Linux") -> "linux"
    system.startsWith("Windows") -> "windows"
    else -> system
  }
  val processor = when (architecture) {
    "amd64",
    "x86_64" -> "x64"
    "aarch64" -> "arm64"
    else -> architecture
  }
  return "$name-$processor"
}

internal fun bundledExecutable(
  plugin: Path,
  system: String = System.getProperty("os.name"),
  architecture: String = System.getProperty("os.arch")
): Path {
  val platform = platform(
    system = system,
    architecture = architecture
  )
  val name = when {
    platform.startsWith("windows") -> "kotlinformat.exe"
    else -> "kotlinformat"
  }
  val executable = plugin.resolve("formatter/$platform/$name")
  return when {
    !executable.exists() -> throw FormatterUnavailableException(
      "The kotlinformat plugin has no formatter for $system on $architecture. Set the path of a kotlinformat command " +
          "that runs there in Settings | Tools | kotlinformat."
    )
    // Neither the plugin's zip nor every IDE's way of unpacking it keeps the permission to run the file.
    !executable.isExecutable() &&
        !executable
          .toFile()
          .setExecutable(true) -> throw FormatterUnavailableException("Cannot make $executable executable")
    else -> executable
  }
}

private fun pluginDirectory(): Path? = PathManager
  .getJarForClass(ProjectSettings::class.java)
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
