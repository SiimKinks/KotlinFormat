package com.siimkinks.kotlinformat.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.language.base.plugins.LifecycleBasePlugin
import java.io.File

/**
 * Adds `kotlinformat`, which formats every Kotlin file under the project directory, and `kotlinformatCheck`, which
 * fails when one of them is not formatted. `check` depends on `kotlinformatCheck`. Apply it to the root project.
 *
 * Set the Gradle property `kotlinformat.executable` to run a local command. Otherwise the formatter comes from the
 * `kotlinformat` configuration. Unless the build declares a dependency there, it is the version the project's
 * `.kotlinformat` file requires, or else the version of this plugin.
 */
public abstract class KotlinformatPlugin : Plugin<Project> {
  override fun apply(project: Project) {
    project.pluginManager.apply(LifecycleBasePlugin::class.java)
    val directory = project.projectDir
    val executable = project
      .providers
      .gradleProperty("kotlinformat.executable")
      .orNull
      ?.let(project::file)
    val configFile = findConfigFile(directory)
    val version = project.formatterVersion(configFile)
    val formatter = project.configurations.create("kotlinformat") { configuration ->
      configuration.description = "The formatter that the kotlinformat tasks run."
      configuration.isCanBeConsumed = false
      configuration.defaultDependencies { dependencies ->
        dependencies.add(project.dependencies.create("$FORMATTER:${version.get()}"))
      }
    }
    val sources = project.fileTree(directory) { tree ->
      tree.include("**/*.kt", "**/*.kts")
      tree.exclude("**/build/**", "**/.*/**/*")
    }
    val configFiles = project.fileTree(directory) { tree ->
      tree.include("**/$CONFIG_FILE")
      tree.exclude("**/build/**")
    }

    fun configure(task: FormatterTask) {
      task.directory.set(directory)
      task.cacheDirectory.set(
        project
          .layout
          .buildDirectory
          .dir("kotlinformat/cache")
      )
      task.sources.from(sources)
      task.configFiles.from(configFiles)
      if (configFile != null) task.configFiles.from(configFile)
      when (executable) {
        null -> task.formatterClasspath.from(formatter)
        else -> task.executable.set(executable)
      }
    }

    val tasks = project.tasks
    val format = tasks.register("kotlinformat", KotlinformatTask::class.java) { task ->
      task.group = "formatting"
      task.description = "Formats every Kotlin file under the project directory."
      configure(task)
      if (executable == null) task.dependsOn(formatter)
      task.onlyIf("there are Kotlin files") { !(it as KotlinformatTask).sources.isEmpty }
    }
    val check = tasks.register("kotlinformatCheck", KotlinformatCheckTask::class.java) { task ->
      task.group = "verification"
      task.description = "Fails if a Kotlin file under the project directory is not formatted."
      task.formatTask.set(project.absoluteProjectPath(format.name))
      task.report.set(
        project
          .layout
          .buildDirectory
          .file("reports/kotlinformat/check.txt")
      )
      configure(task)
      task.mustRunAfter(format)
    }
    tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME) { it.dependsOn(check) }
  }
}

internal val pluginVersion = checkNotNull(KotlinformatPlugin::class.java.getResource("version.txt"))
  .readText()
  .trim()

private const val CONFIG_FILE = ".kotlinformat"
private const val FORMATTER = "com.siimkinks.kotlinformat:kotlinformat-cli"

private val versionLine = Regex("""(?m)^\s*version\s*=\s*(.+?)\s*$""")

private fun Project.formatterVersion(
  configFile: File?
) = when (configFile) {
  null -> providers.provider { pluginVersion }
  else -> providers
    .fileContents(layout.projectDirectory.file(configFile.absolutePath))
    .asText
    .map(::requiredVersion)
    .orElse(pluginVersion)
}

internal fun requiredVersion(config: String) = versionLine
  .find(config)
  ?.groupValues
  ?.get(1)

internal tailrec fun findConfigFile(
  directory: File?
): File? = when {
  directory == null -> null
  File(directory, CONFIG_FILE).isFile -> File(directory, CONFIG_FILE)
  File(directory, ".git").exists() -> null
  else -> findConfigFile(directory.parentFile)
}
