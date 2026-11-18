package com.siimkinks.kotlinformat

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.defaultRules
import java.io.File

/**
 * The contents of a `.kotlinformat` file, which holds a project's options so that every way of running the formatter
 * produces the same output.
 *
 * Each line is `option = value`, using the option names of [FormatConfig] and of this class. `disabledRules` and
 * `exclude` take values separated by commas. Blank lines and lines starting with `#` are ignored.
 */
public data class ConfigFile(
  val config: FormatConfig = FormatConfig(),
  /** The formatter version the project requires, or null when any version may format it. */
  val version: String? = null,
  /** Whether `.kts` files are formatted. */
  val formatScripts: Boolean = true,
  /**
   * Files and directories that are not formatted, as paths relative to the config file's directory. `*` and `?` match
   * within a name, and `**` matches across directories. A pattern that matches a directory excludes everything in it.
   */
  val exclude: List<String> = emptyList()
) {
  private val excluded by lazy {
    exclude.map(::globRegex)
  }

  /** Whether the file at [path] is formatted. The path is relative to the config file's directory and uses `/`. */
  public fun formats(path: String): Boolean = when {
    !formatScripts && path.endsWith(".kts") -> false
    else -> path
      .pathAndParents()
      .none { candidate ->
        excluded.any { it.matches(candidate) }
      }
  }

  public companion object {
    public const val NAME: String = ".kotlinformat"

    /** Parses the text of a config file. Anything it does not understand is an [InvalidConfigException]. */
    public fun parse(text: String): ConfigFile {
      val seen = HashSet<String>()
      return text
        .lineSequence()
        .mapIndexedNotNull { index, line ->
          parseSetting(
            line = line.trim(),
            number = index + 1
          )
        }
        .fold(ConfigFile()) { file, setting ->
          if (!seen.add(setting.option)) {
            setting.fail("`${setting.option}` is set more than once")
          }
          file.with(setting)
        }
    }

    /**
     * Finds the config file for sources in [directory]: the nearest one in the directory or its parents, looking no
     * further up than the root of the Git repository.
     */
    public fun find(directory: File): File? = find(
      directory = directory,
      found = HashMap()
    )

    /**
     * Like [find], but remembers the answer for each directory it looks in [found], so that finding the config files
     * for many directories of one tree looks in each directory once.
     */
    public fun find(
      directory: File,
      found: MutableMap<File, File?>
    ): File? = findFrom(
      directory = directory.absoluteFile,
      found = found
    )
  }
}

/** A config file line that is not a known option with a valid value. [line] is its 1-based number in the file. */
public class InvalidConfigException(
  public val line: Int,
  public val description: String
) : RuntimeException("$line: $description")

private class Setting(
  private val line: Int,
  val option: String,
  val value: String
) {
  fun fail(
    description: String
  ): Nothing = throw InvalidConfigException(
    line = line,
    description = description
  )

  fun positiveNumber(): Int = value
    .toIntOrNull()
    ?.takeIf { it > 0 }
    ?: fail("`$option` must be a positive number, not `$value`")

  fun boolean(): Boolean = when (value) {
    "true" -> true
    "false" -> false
    else -> fail("`$option` must be `true` or `false`, not `$value`")
  }

  fun typeInference(): TypeInference = TypeInference
    .entries
    .firstOrNull { it.name == value }
    ?: fail("`$option` must be one of ${TypeInference.entries.joinToString()}, not `$value`")

  fun rules(): Set<String> {
    val rules = list().toSet()
    val unknown = rules
      .firstOrNull { it !in ruleIds }
      ?: return rules
    fail("Unknown rule `$unknown`. The rules are ${ruleIds.joinToString()}")
  }

  fun globs(): List<String> = list().map { glob ->
    val path = glob.trimEnd('/')
    if (path.isEmpty() || path.startsWith("/") || '\\' in path) {
      fail("`$option` takes paths relative to this file that use `/`, not `$glob`")
    }
    path
  }

  private fun list() = value
    .split(',')
    .map(String::trim)
    .filter(String::isNotEmpty)
}

private val ruleIds by lazy {
  defaultRules(FormatConfig())
    .map(Rule::id)
}

private val globToken = Regex("""\*\*/|\*\*|\*|\?|[^*?]+""")

private fun parseSetting(line: String, number: Int): Setting? {
  if (line.isEmpty() || line.startsWith("#")) return null
  val setting = Setting(
    line = number,
    option = line
      .substringBefore('=')
      .trim(),
    value = line
      .substringAfter(
        delimiter = '=',
        missingDelimiterValue = ""
      )
      .trim()
  )
  if (setting.option.isEmpty() || setting.value.isEmpty()) {
    setting.fail("Expected `option = value`, not `$line`")
  }
  return setting
}

private fun ConfigFile.with(
  setting: Setting
): ConfigFile = when (setting.option) {
  "version" -> copy(version = setting.value)
  "maxLineLength" -> copy(
    config = config.copy(
      maxLineLength = setting.positiveNumber()
    )
  )
  "indent" -> copy(
    config = config.copy(
      indent = setting.positiveNumber()
    )
  )
  "continuationIndent" -> copy(
    config = config.copy(
      continuationIndent = setting.positiveNumber()
    )
  )
  "namedArgumentsOnSeparateLines" -> copy(
    config = config.copy(
      namedArgumentsOnSeparateLines = setting.boolean()
    )
  )
  "trailingCommas" -> copy(
    config = config.copy(
      trailingCommas = setting.boolean()
    )
  )
  "spaceAroundRanges" -> copy(
    config = config.copy(
      spaceAroundRanges = setting.boolean()
    )
  )
  "typeInference" -> copy(
    config = config.copy(
      typeInference = setting.typeInference()
    )
  )
  "explicitApi" -> copy(
    config = config.copy(
      explicitApi = setting.boolean()
    )
  )
  "disabledRules" -> copy(
    config = config.copy(
      disabledRules = setting.rules()
    )
  )
  "formatScripts" -> copy(formatScripts = setting.boolean())
  "exclude" -> copy(exclude = setting.globs())
  else -> setting.fail("Unknown option `${setting.option}`")
}

private fun findFrom(
  directory: File?,
  found: MutableMap<File, File?>
): File? = when (directory) {
  null -> null
  in found -> found[directory]
  else -> {
    val file = File(directory, ConfigFile.NAME)
    when {
      file.isFile -> file
      File(directory, ".git").exists() -> null
      else -> findFrom(
        directory = directory.parentFile,
        found = found
      )
    }
    .also {
      found[directory] = it
    }
  }
}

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
