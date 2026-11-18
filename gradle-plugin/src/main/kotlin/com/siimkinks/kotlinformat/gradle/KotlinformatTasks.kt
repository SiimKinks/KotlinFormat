package com.siimkinks.kotlinformat.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.LocalState
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SkipWhenEmpty
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

/** Runs the command-line formatter on a directory, in its own process so that its classpath stays out of the build. */
@DisableCachingByDefault(because = "Each kotlinformat task decides whether its result can be cached")
public abstract class AbstractKotlinformatTask : DefaultTask() {
  /** The Kotlin files the formatter finds under [directory]. */
  @get:InputFiles
  @get:SkipWhenEmpty
  @get:IgnoreEmptyDirectories
  @get:PathSensitive(PathSensitivity.RELATIVE)
  public abstract val sources: ConfigurableFileCollection

  /** The `.kotlinformat` files that can apply to the sources. */
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  public abstract val configFiles: ConfigurableFileCollection

  /** The formatter's command-line jar and its dependencies. */
  @get:Classpath
  public abstract val formatterClasspath: ConfigurableFileCollection

  /** The directory to format. */
  @get:Internal
  public abstract val directory: DirectoryProperty

  /** Where the formatter remembers the files it found formatted, so that later runs do not format them again. */
  @get:LocalState
  public abstract val cacheDirectory: DirectoryProperty

  @get:Inject
  protected abstract val execOperations: ExecOperations

  internal fun runFormatter(
    vararg options: String
  ): FormatterResult {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val result = execOperations.javaexec { spec ->
      spec.classpath(formatterClasspath)
      spec.mainClass.set("com.siimkinks.kotlinformat.cli.MainKt")
      spec.workingDir = directory
        .get()
        .asFile
      spec.jvmArgs(
        "-XX:TieredStopAtLevel=1",
        "-Dfile.encoding=UTF-8",
        "-Dstdout.encoding=UTF-8",
        "-Dstderr.encoding=UTF-8"
      )
      spec.args(
        "--cache-dir",
        cacheDirectory
          .get()
          .asFile
          .path,
        *options,
        "."
      )
      spec.standardOutput = out
      spec.errorOutput = err
      spec.isIgnoreExitValue = true
    }
    return FormatterResult(
      exitCode = result.exitValue,
      out = out.toString(Charsets.UTF_8),
      err = err.toString(Charsets.UTF_8)
    )
  }
}

/** Formats Kotlin files in place. */
@UntrackedTask(because = "It rewrites its own input files")
public abstract class KotlinformatTask : AbstractKotlinformatTask() {
  @TaskAction
  public fun format() {
    val result = runFormatter()
    if (result.exitCode != 0) throw result.failure()
  }
}

/** Fails when a Kotlin file is not formatted, and names the files and the task that formats them. */
@CacheableTask
public abstract class KotlinformatCheckTask : AbstractKotlinformatTask() {
  /** Lists the files that need formatting, one path per line relative to [directory]. */
  @get:OutputFile
  public abstract val report: RegularFileProperty

  /** The path of the task that the failure message tells the user to run. */
  @get:Internal
  public abstract val formatTask: Property<String>

  @TaskAction
  public fun check() {
    val result = runFormatter("--check")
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
    if (result.exitCode == 0) return
    files.forEach(logger::error)
    val count = when (files.size) {
      1 -> "1 file needs"
      else -> "${files.size} files need"
    }
    throw GradleException("$count formatting. To fix, run: ./gradlew ${formatTask.get()}")
  }
}

internal class FormatterResult(
  val exitCode: Int,
  val out: String,
  private val err: String
) {
  fun failure(): GradleException = GradleException(
    err.trim()
      .ifEmpty { "kotlinformat exited with code $exitCode" }
  )
}
