package com.siimkinks.kotlinformat.intellij

import com.intellij.openapi.vfs.VfsUtilCore
import com.intellij.openapi.vfs.VirtualFile
import java.io.IOException

internal enum class FormattingMode {
  AUTOMATIC,
  ALWAYS,
  NEVER
}

internal fun isEnabledFor(
  file: VirtualFile,
  mode: FormattingMode
): Boolean = isEnabledFor(
  fileName = file.name,
  mode = mode,
  configFormats = {
    findConfigFile(
      directory = file.parent,
      parent = VirtualFile::getParent,
      configFile = {
        it.findChild(CONFIG_FILE)
          ?.takeUnless(VirtualFile::isDirectory)
      },
      isRepositoryRoot = { it.findChild(".git") != null }
    )
    ?.let { config ->
      configFormats(
        config = config,
        file = file
      )
    }
  }
)

internal fun isEnabledFor(
  fileName: String,
  mode: FormattingMode,
  configFormats: () -> Boolean?
): Boolean = isKotlin(fileName) &&
    when (mode) {
      FormattingMode.AUTOMATIC -> configFormats() == true
      FormattingMode.ALWAYS -> configFormats() != false
      FormattingMode.NEVER -> false
    }

internal tailrec fun <D : Any, F : Any> findConfigFile(
  directory: D?,
  parent: (D) -> D?,
  configFile: (D) -> F?,
  isRepositoryRoot: (D) -> Boolean
): F? {
  val config = directory?.let(configFile)
  return when {
    directory == null || config != null -> config
    isRepositoryRoot(directory) -> null
    else -> findConfigFile(
      directory = parent(directory),
      parent = parent,
      configFile = configFile,
      isRepositoryRoot = isRepositoryRoot
    )
  }
}

internal fun configFormats(
  config: String,
  path: String
): Boolean {
  val settings = config
    .lineSequence()
    .map(String::trim)
    .filterNot { it.isEmpty() || it.startsWith("#") }
    .associate { line ->
      val option = line.substringBefore('=')
      val value = line.substringAfter(
        delimiter = '=',
        missingDelimiterValue = ""
      )
      option.trim() to value.trim()
    }
  val excluded = settings["exclude"]
    .orEmpty()
    .split(',')
    .map(String::trim)
    .map { it.trimEnd('/') }
    .filter(String::isNotEmpty)
    .map(::globRegex)
  return when {
    settings["formatScripts"] == "false" && path.endsWith(".kts") -> false
    else -> path
      .pathAndParents()
      .none { candidate ->
        excluded.any { it.matches(candidate) }
      }
  }
}

private fun configFormats(
  config: VirtualFile,
  file: VirtualFile
): Boolean {
  val text = try {
    VfsUtilCore.loadText(config)
  } catch (e: IOException) {
    return true
  }
  return configFormats(
    config = text,
    path = VfsUtilCore
      .getRelativePath(file, config.parent, '/')
      ?: return true
  )
}

private fun isKotlin(
  fileName: String
): Boolean = fileName.substringAfterLast(
  delimiter = '.',
  missingDelimiterValue = ""
) in kotlinExtensions

private fun String.pathAndParents(): Sequence<String> = generateSequence(this) { path ->
  path
    .substringBeforeLast(
      delimiter = '/',
      missingDelimiterValue = ""
    )
    .ifEmpty { null }
}

private fun globRegex(glob: String): Regex = globToken
  .findAll(glob)
  .joinToString("") {
    when (it.value) {
      "**/" -> "(?:.*/)?"
      "**" -> ".*"
      "*" -> "[^/]*"
      "?" -> "[^/]"
      else -> Regex.escape(it.value)
    }
  }
  .toRegex()

private val globToken = Regex("""\*\*/|\*\*|\*|\?|[^*?]+""")

private const val CONFIG_FILE = ".kotlinformat"

private val kotlinExtensions = setOf("kt", "kts")
