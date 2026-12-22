package com.siimkinks.kotlinformat.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Destroys
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.LocalState
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SkipWhenEmpty
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

/** A task that runs the command-line formatter on a directory. */
public interface FormatterTask {
  /** The Kotlin files the formatter finds under [directory]. */
  public val sources: ConfigurableFileCollection

  /** The `.kotlinformat` files that can apply to the sources. */
  public val configFiles: ConfigurableFileCollection

  /** An executable to run instead of resolving the command-line jar. */
  public val executable: RegularFileProperty

  /** The formatter's command-line jar and its dependencies. */
  public val formatterClasspath: ConfigurableFileCollection

  /** The directory to format. */
  public val directory: DirectoryProperty

  /** Where the formatter remembers the files it found formatted, so that later runs do not format them again. */
  public val cacheDirectory: DirectoryProperty
}

/** Formats Kotlin files in place. */
@UntrackedTask(because = "It rewrites its own input files")
public abstract class KotlinformatTask : DefaultTask(), FormatterTask {
  // Gradle forgets the content it has read of files that a task destroys. Without this, `kotlinformatCheck` in the
  // same build can record its result for the content a build script had before formatting. Declaring the files as
  // outputs would fail a build that also compiles them.
  @get:Destroys
  abstract override val sources: ConfigurableFileCollection

  @get:Internal
  abstract override val configFiles: ConfigurableFileCollection

  @get:Internal
  abstract override val executable: RegularFileProperty

  @get:Internal
  abstract override val formatterClasspath: ConfigurableFileCollection

  @get:Internal
  abstract override val directory: DirectoryProperty

  @get:Internal
  abstract override val cacheDirectory: DirectoryProperty

  @get:Inject
  protected abstract val execOperations: ExecOperations

  @TaskAction
  public fun format() {
    val result = execOperations.runFormatter(this)
    if (result.exitCode != 0) throw result.failure()
    result.messages.forEach(logger::warn)
  }
}

/** Fails when a Kotlin file is not formatted, and names the files and the task that formats them. */
@CacheableTask
public abstract class KotlinformatCheckTask : DefaultTask(), FormatterTask {
  @get:InputFiles
  @get:SkipWhenEmpty
  @get:IgnoreEmptyDirectories
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract override val sources: ConfigurableFileCollection

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract override val configFiles: ConfigurableFileCollection

  @get:Optional
  @get:InputFile
  @get:PathSensitive(PathSensitivity.NONE)
  abstract override val executable: RegularFileProperty

  @get:Classpath
  abstract override val formatterClasspath: ConfigurableFileCollection

  @get:Internal
  abstract override val directory: DirectoryProperty

  @get:LocalState
  abstract override val cacheDirectory: DirectoryProperty

  @get:Inject
  protected abstract val execOperations: ExecOperations

  /** Lists the files that need formatting, one path per line relative to [directory]. */
  @get:OutputFile
  public abstract val report: RegularFileProperty

  /** The path of the task that the failure message tells the user to run. */
  @get:Internal
  public abstract val formatTask: Property<String>

  @TaskAction
  public fun check() {
    val result = execOperations.runFormatter(this, "--check")
    val files = result
      .out
      .lines()
      .filter(String::isNotEmpty)
      .map {
        File(it)
          .normalize()
          .invariantSeparatorsPath
      }
    if (result.exitCode > 1 || (result.exitCode == 1 && files.isEmpty())) {
      throw result.failure()
    }
    report
      .get()
      .asFile
      .writeText(files.joinToString("") { "$it\n" })
    val warnings = when (result.exitCode) {
      0 -> result.messages
      // The last message counts the unformatted files and names the command that formats them.
      else -> result.messages.dropLast(1)
    }
    warnings.forEach(logger::warn)
    if (result.exitCode == 0) return
    files.forEach(logger::error)
    val count = when (files.size) {
      1 -> "1 file needs"
      else -> "${files.size} files need"
    }
    throw GradleException("$count formatting. To fix, run: ./gradlew ${formatTask.get()}")
  }
}

private fun ExecOperations.runFormatter(
  task: FormatterTask,
  vararg options: String
): FormatterResult {
  val out = ByteArrayOutputStream()
  val err = ByteArrayOutputStream()
  val arguments = listOf(
    "--cache-dir",
    task.cacheDirectory
      .get()
      .asFile
      .path,
    *options,
    "."
  )
  val directory = task
    .directory
    .get()
    .asFile
  val result = when (val executable = task.executable.asFile.orNull) {
    null -> javaexec { spec ->
      spec.classpath(task.formatterClasspath)
      spec.mainClass.set("com.siimkinks.kotlinformat.cli.MainKt")
      spec.jvmArgs(
        "-XX:TieredStopAtLevel=1",
        "-Dfile.encoding=UTF-8",
        "-Dstdout.encoding=UTF-8",
        "-Dstderr.encoding=UTF-8"
      )
      spec.workingDir = directory
      spec.args(arguments)
      spec.standardOutput = out
      spec.errorOutput = err
      spec.isIgnoreExitValue = true
    }
    else -> exec { spec ->
      spec.executable(executable)
      spec.workingDir = directory
      spec.args(arguments)
      spec.standardOutput = out
      spec.errorOutput = err
      spec.isIgnoreExitValue = true
    }
  }
  return FormatterResult(
    exitCode = result.exitValue,
    out = out.toString(Charsets.UTF_8),
    err = err.toString(Charsets.UTF_8)
  )
}

internal class FormatterResult(
  val exitCode: Int,
  val out: String,
  private val err: String
) {
  val messages = err
    .lines()
    .filter(String::isNotEmpty)

  fun failure(): GradleException = GradleException(
    err.trim()
      .ifEmpty { "kotlinformat exited with code $exitCode" }
  )
}
