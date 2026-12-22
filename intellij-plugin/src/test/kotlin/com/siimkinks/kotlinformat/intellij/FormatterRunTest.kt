package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.io.path.Path
import kotlin.io.path.createFile
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists

class FormatterRunTest : BasePlatformTestCase() {
  fun testFailureReportsTheFormatterMessage() {
    val file = Path("/project/src/Main.kt")
    val run = FormatterRun(
      command = {
        formatterCommand(
          file = file,
          executable = ""
        )
      },
      input = "fun main( {}",
      timeout = Duration.ofMinutes(1)
    )

    assertThat(run.execute())
      .isEqualTo(FormatterResult.Failed("$file:1:11: unexpected syntax"))
  }

  fun testTimeoutStopsAFormatterThatDoesNotReadItsInput() {
    val directory = createTempDirectory()
    val run = FormatterRun(
      command = { sleeper(directory.resolve("started")) },
      input = unreadInput,
      timeout = Duration.ofSeconds(2)
    )
    val executor = Executors.newSingleThreadExecutor()
    val outcome = try {
      executor
        .submit(run::execute)
        .get(1, TimeUnit.MINUTES)
    } finally {
      executor.shutdownNow()
      directory
        .toFile()
        .deleteRecursively()
    }

    assertThat(outcome)
      .isEqualTo(FormatterResult.Failed("kotlinformat did not finish within 2 seconds"))
  }

  fun testCancelStopsTheRunningFormatterProcess() {
    val directory = createTempDirectory()
    val started = directory.resolve("started")
    val run = FormatterRun(
      command = { sleeper(started) },
      input = unreadInput,
      timeout = Duration.ofMinutes(10)
    )
    val executor = Executors.newSingleThreadExecutor()
    val outcome = try {
      val result = executor.submit(run::execute)
      while (!started.exists() && !result.isDone) {
        Thread.sleep(10)
      }
      run.cancel()
      result.get(1, TimeUnit.MINUTES)
    } finally {
      executor.shutdownNow()
      directory
        .toFile()
        .deleteRecursively()
    }

    assertThat(outcome)
      .isEqualTo(FormatterResult.Cancelled)
  }

  private fun sleeper(started: Path) = FormatterCommand(
    commandLine = listOf(
      Path(System.getProperty("java.home"), "bin", "java")
        .toString(),
      "-cp",
      System.getProperty("java.class.path"),
      Sleeper::class.java.name,
      started.toString()
    )
  )
}

private val unreadInput = "fun main() {}\n".repeat(100_000)

object Sleeper {
  @JvmStatic
  fun main(args: Array<String>) {
    Path(args.single())
      .createFile()
    Thread.sleep(Long.MAX_VALUE)
  }
}
