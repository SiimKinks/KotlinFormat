package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.io.path.Path

class FormatterCommandTest {
  @Test
  fun `runs the bundled formatter on stdin as the named file`() {
    val command = FormatterCommand.bundled(
      java = Path("/jdk/bin/java"),
      classpath = listOf(
        Path("/plugin/formatter/cli.jar"),
        Path("/plugin/formatter/core.jar")
      ),
      file = Path("/project/src/Main.kt")
    )

    assertThat(command).isEqualTo(
      FormatterCommand(
        commandLine = listOf(
          "/jdk/bin/java",
          "-XX:TieredStopAtLevel=1",
          "-Dfile.encoding=UTF-8",
          "-Dstdout.encoding=UTF-8",
          "-Dstderr.encoding=UTF-8",
          "-cp",
          "/plugin/formatter/cli.jar${File.pathSeparator}/plugin/formatter/core.jar",
          "com.siimkinks.kotlinformat.cli.MainKt",
          "--stdin-name",
          "/project/src/Main.kt",
          "-"
        )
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
