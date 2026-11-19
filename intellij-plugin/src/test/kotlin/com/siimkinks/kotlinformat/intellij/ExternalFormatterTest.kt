package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.application.PathManager
import com.intellij.openapi.components.service
import com.intellij.openapi.util.SystemInfo
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import com.intellij.util.EnvironmentUtil
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.time.Duration
import kotlin.io.path.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.setPosixFilePermissions
import kotlin.io.path.writeText

class ExternalFormatterTest : BasePlatformTestCase() {
  override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()

  override fun shouldRunTest(): Boolean = !SystemInfo.isWindows && super.shouldRunTest()

  override fun tearDown() {
    try {
      service<ApplicationSettings>()
        .loadState(ApplicationSettings.State())
      project
        .service<ProjectSettings>()
        .loadState(ProjectSettings.State())
    } finally {
      super.tearDown()
    }
  }

  fun testReformatCodeRunsTheExternalExecutable() {
    service<ApplicationSettings>().executable = script(
      """
        |#!/bin/sh
        |cat > /dev/null
        |printf 'arguments: %s\njava home: %s\n' "$*" "${'$'}JAVA_HOME"
      """.trimMargin()
    )
    .toString()
    project
      .service<ProjectSettings>()
      .mode = FormattingMode.ALWAYS
    val file = myFixture
      .configureByText("Main.kt", "fun main() {}\n")
      .virtualFile
      .toNioPath()

    myFixture.performEditorAction(IdeActions.ACTION_EDITOR_REFORMAT)

    val javaHome = EnvironmentUtil
      .getValue("JAVA_HOME")
      ?.ifEmpty { null }
      ?: System.getProperty("java.home")
    assertThat(myFixture.editor.document.text)
      .isEqualTo("arguments: --stdin-name $file -\njava home: $javaHome\n")
  }

  fun testSettingChoosesTheBundledFormatterOrTheExecutable() {
    val executable = script("#!/bin/sh\n")
    val file = Path("/project/src/Main.kt")
    val bundled = FormatterCommand
      .bundled(
        java = Path(System.getProperty("java.home"), "bin", "java"),
        classpath = PathManager
          .getPluginsDir()
          .resolve("kotlinformat/formatter")
          .listDirectoryEntries("*.jar")
          .sorted(),
        file = file
      )
      .commandLine
    val external = listOf(
      executable.toString(),
      "--stdin-name",
      "/project/src/Main.kt",
      "-"
    )

    assertThat(
      mapOf(
        "empty" to "",
        "blank" to "  ",
        "a path" to executable.toString(),
        "a path with spaces around it" to " $executable "
      )
      .mapValues {
        formatterCommand(
          file = file,
          executable = it.value
        )
        .commandLine
      }
    )
    .isEqualTo(
      mapOf(
        "empty" to bundled,
        "blank" to bundled,
        "a path" to external,
        "a path with spaces around it" to external
      )
    )
  }

  fun testUnusableExecutableIsReportedWithItsPath() {
    val directory = Path(myFixture.tempDirFixture.tempDirPath)
    val notExecutable = directory
      .resolve("not-executable")
      .apply {
        writeText("#!/bin/sh\n")
      }
    val folder = directory
      .resolve("folder")
      .createDirectories()
    val paths = mapOf(
      "missing" to "$directory/missing/kotlinformat",
      "not executable" to notExecutable.toString(),
      "directory" to folder.toString(),
      "relative" to "bin/kotlinformat"
    )

    assertThat(
      paths.mapValues {
        FormatterRun(
          command = {
            formatterCommand(
              file = Path("/project/src/Main.kt"),
              executable = it.value
            )
          },
          input = "",
          timeout = Duration.ofMinutes(1)
        )
        .execute()
      }
    )
    .isEqualTo(
      mapOf(
        "missing" to unusable(
          path = "$directory/missing/kotlinformat",
          problem = "does not exist"
        ),
        "not executable" to unusable(
          path = notExecutable.toString(),
          problem = "is not an executable file"
        ),
        "directory" to unusable(
          path = folder.toString(),
          problem = "is not an executable file"
        ),
        "relative" to unusable(
          path = "bin/kotlinformat",
          problem = "is not an absolute path"
        )
      )
    )
  }

  private fun script(
    text: String
  ): Path = Path(myFixture.tempDirFixture.tempDirPath)
    .resolve("kotlinformat")
    .apply {
      writeText(text)
      setPosixFilePermissions(PosixFilePermissions.fromString("rwx------"))
    }

  private fun unusable(
    path: String,
    problem: String
  ): FormatterResult = FormatterResult.Failed(
    "The kotlinformat executable $path $problem. Change it in Settings | Tools | kotlinformat, or clear it to use the " +
        "bundled formatter."
  )
}
