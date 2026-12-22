package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.createFile
import kotlin.io.path.createParentDirectories
import kotlin.io.path.isExecutable

class FormatterCommandTest {
  @TempDir
  lateinit var plugin: Path

  @Test
  fun `runs the bundled formatter on stdin as the named file`() {
    val command = FormatterCommand.bundled(
      executable = Path("/plugin/formatter/linux-x64/kotlinformat"),
      file = Path("/project/src/Main.kt")
    )

    assertThat(command).isEqualTo(
      FormatterCommand(
        commandLine = listOf(
          "/plugin/formatter/linux-x64/kotlinformat",
          "--stdin-name",
          "/project/src/Main.kt",
          "-"
        )
      )
    )
  }

  @Test
  fun `each system and processor has the name of its executable's directory`() {
    val platforms = mapOf(
      "Mac OS X" to "x86_64" to "macos-x64",
      "Mac OS X" to "aarch64" to "macos-arm64",
      "Linux" to "amd64" to "linux-x64",
      "Linux" to "aarch64" to "linux-arm64",
      "Windows 11" to "amd64" to "windows-x64",
      "Windows 11" to "aarch64" to "windows-arm64",
      "Linux" to "riscv64" to "linux-riscv64",
      "FreeBSD" to "amd64" to "FreeBSD-x64"
    )

    assertThat(
      platforms.mapValues { (host, _) ->
        platform(
          system = host.first,
          architecture = host.second
        )
      }
    )
    .isEqualTo(platforms)
  }

  @Test
  fun `the bundled executable for the platform can be run or is reported as missing`() {
    val bundled = plugin
      .resolve("formatter/linux-x64/kotlinformat")
      .createParentDirectories()
      .createFile()

    val executable = bundledExecutable(
      plugin = plugin,
      system = "Linux",
      architecture = "amd64"
    )
    val error = assertThrows<FormatterUnavailableException> {
      bundledExecutable(
        plugin = plugin,
        system = "Windows 11",
        architecture = "aarch64"
      )
    }

    assertThat(
      listOf(
        executable,
        executable.isExecutable(),
        error.message
      )
    )
    .isEqualTo(
      listOf(
        bundled,
        true,
        "The kotlinformat plugin has no formatter for Windows 11 on aarch64. Set the path of a kotlinformat command " +
            "that runs there in Settings | Tools | kotlinformat."
      )
    )
  }

  @Test
  fun `runs an external executable on stdin, with the IDE's runtime as JAVA_HOME when there is none`() {
    val environments = mapOf(
      "JAVA_HOME not set" to mapOf("PATH" to "/usr/bin"),
      "JAVA_HOME empty" to mapOf("JAVA_HOME" to ""),
      "JAVA_HOME set" to mapOf("JAVA_HOME" to "/jdk")
    )
    val commandLine = listOf(
      "/opt/kotlinformat/bin/kotlinformat",
      "--stdin-name",
      "/project/src/Main.kt",
      "-"
    )

    assertThat(
      environments.mapValues { (_, environment) ->
        FormatterCommand.external(
          executable = Path("/opt/kotlinformat/bin/kotlinformat"),
          file = Path("/project/src/Main.kt"),
          environment = environment,
          javaHome = "/ide/jbr"
        )
      }
    )
    .isEqualTo(
      mapOf(
        "JAVA_HOME not set" to FormatterCommand(
          commandLine = commandLine,
          environment = mapOf("JAVA_HOME" to "/ide/jbr")
        ),
        "JAVA_HOME empty" to FormatterCommand(
          commandLine = commandLine,
          environment = mapOf("JAVA_HOME" to "/ide/jbr")
        ),
        "JAVA_HOME set" to FormatterCommand(commandLine = commandLine)
      )
    )
  }
}
