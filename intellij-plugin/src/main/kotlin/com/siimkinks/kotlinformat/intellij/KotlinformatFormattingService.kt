package com.siimkinks.kotlinformat.intellij

import com.intellij.formatting.service.AsyncDocumentFormattingService
import com.intellij.formatting.service.AsyncFormattingRequest
import com.intellij.formatting.service.FormattingService
import com.intellij.openapi.components.service
import com.intellij.openapi.vfs.toNioPathOrNull
import com.intellij.psi.PsiFile
import java.time.Duration

internal class KotlinformatFormattingService : AsyncDocumentFormattingService() {
  override fun getFeatures(): Set<FormattingService.Feature> = emptySet()

  override fun canFormat(file: PsiFile): Boolean = file
    .virtualFile
    ?.takeIf { it.toNioPathOrNull() != null }
    ?.let {
      isEnabledFor(
        file = it,
        mode = file
          .project
          .service<ProjectSettings>()
          .mode
      )
    } == true

  override fun createFormattingTask(
    request: AsyncFormattingRequest
  ): FormattingTask? {
    val file = request
      .context
      .virtualFile
      ?.toNioPathOrNull()
      ?: return null
    val text = request.documentText
    val executable = service<ApplicationSettings>().executable
    val run = FormatterRun(
      command = {
        formatterCommand(
          file = file,
          executable = executable
        )
      },
      input = text,
      timeout = formatterTimeout
    )
    return object : FormattingTask {
      override fun run() {
        when (val result = run.execute()) {
          is FormatterResult.Formatted -> request.onTextReady(result.text.takeIf { it != text })
          is FormatterResult.Failed -> request.onError(NAME, result.message)
          FormatterResult.Cancelled -> Unit
        }
      }

      override fun cancel(): Boolean = run.cancel()

      override fun isRunUnderProgress(): Boolean = true
    }
  }

  override fun getTimeout(): Duration = formatterTimeout

  override fun getNotificationGroupId(): String = NAME

  override fun getName(): String = NAME
}

private const val NAME = "kotlinformat"
