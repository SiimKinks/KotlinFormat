package com.siimkinks.kotlinformat.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.language.base.plugins.LifecycleBasePlugin
import java.io.File

/**
 * Adds `kotlinformat`, which formats every Kotlin file under the project directory, and `kotlinformatCheck`, which
 * fails when one of them is not formatted. `check` depends on `kotlinformatCheck`. Apply it to the root project.
 *
 * The plugin bundles the formatter of its own version. Set the Gradle property `kotlinformat.executable` to run another
 * `kotlinformat` command instead.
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
      if (executable != null) task.executable.set(executable)
    }

    val tasks = project.tasks
    val format = tasks.register("kotlinformat", KotlinformatTask::class.java) { task ->
      task.group = "formatting"
      task.description = "Formats every Kotlin file under the project directory."
      configure(task)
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

private const val CONFIG_FILE = ".kotlinformat"

internal tailrec fun findConfigFile(
  directory: File?
): File? = when {
  directory == null -> null
  File(directory, CONFIG_FILE).isFile -> File(directory, CONFIG_FILE)
  File(directory, ".git").exists() -> null
  else -> findConfigFile(directory.parentFile)
}
