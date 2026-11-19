package com.siimkinks.kotlinformat.intellij

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.util.text.StringUtil
import com.intellij.util.concurrency.AppExecutorUtil
import java.io.IOException
import java.time.Duration

internal class FormatterRun(
  private val command: () -> FormatterCommand,
  private val input: String,
  private val timeout: Duration
) {
  @Volatile
  private var cancelled = false

  @Volatile
  private var handler: CapturingProcessHandler? = null

  fun execute(): FormatterResult {
    val handler = try {
      val formatter = command()
      CapturingProcessHandler(
        GeneralCommandLine(formatter.commandLine)
          .withEnvironment(formatter.environment)
          .withCharset(Charsets.UTF_8)
      )
    } catch (e: FormatterUnavailableException) {
      return FormatterResult.Failed(e.message.orEmpty())
    } catch (e: ExecutionException) {
      return FormatterResult.Failed(e.message ?: e.toString())
    } catch (e: IOException) {
      return FormatterResult.Failed("Cannot find the formatter: ${e.message ?: e}")
    }
    this.handler = handler
    if (cancelled) handler.destroyProcess()
    AppExecutorUtil
      .getAppExecutorService()
      .execute {
        try {
          handler.processInput.use { it.write(input.toByteArray(Charsets.UTF_8)) }
        } catch (e: IOException) {}
      }
    val timeoutMillis = timeout
      .toMillis()
      .toInt()
    val output = when (val indicator = ProgressManager.getGlobalProgressIndicator()) {
      null -> handler.runProcess(timeoutMillis)
      else -> handler.runProcessWithProgressIndicator(indicator, timeoutMillis)
    }
    return when {
      cancelled || output.isCancelled -> FormatterResult.Cancelled
      output.isTimeout -> FormatterResult.Failed("kotlinformat did not finish within ${timeout.seconds} seconds")
      output.exitCode == 0 -> FormatterResult.Formatted(StringUtil.convertLineSeparators(output.stdout))
      else -> FormatterResult.Failed(
        output
          .stderr
          .trim()
          .ifEmpty { "kotlinformat exited with code ${output.exitCode}" }
      )
    }
  }

  fun cancel(): Boolean {
    cancelled = true
    handler?.destroyProcess()
    return true
  }
}

internal val formatterTimeout: Duration = Duration.ofSeconds(30)

internal sealed interface FormatterResult {
  data class Formatted(val text: String) : FormatterResult

  data class Failed(val message: String) : FormatterResult

  data object Cancelled : FormatterResult
}
