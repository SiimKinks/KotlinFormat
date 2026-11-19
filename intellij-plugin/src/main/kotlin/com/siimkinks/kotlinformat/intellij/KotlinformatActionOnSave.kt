package com.siimkinks.kotlinformat.intellij

import com.intellij.ide.actionsOnSave.impl.ActionsOnSaveFileDocumentManagerListener.DocumentUpdatingActionOnSave
import com.intellij.openapi.application.edtWriteAction
import com.intellij.openapi.application.readAction
import com.intellij.openapi.command.executeCommand
import com.intellij.openapi.components.service
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.Document
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.toNioPathOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.nio.file.Path

internal class KotlinformatActionOnSave : DocumentUpdatingActionOnSave() {
  override val presentableName: String = "kotlinformat"

  override fun isEnabledForProject(
    project: Project
  ): Boolean = project
    .service<ProjectSettings>()
    .formatOnSave

  override suspend fun updateDocument(
    project: Project,
    document: Document
  ) {
    val save = readAction {
      saveToFormat(
        project = project,
        document = document
      )
    }
    ?: return
    val run = FormatterRun(
      command = {
        formatterCommand(
          file = save.file,
          executable = service<ApplicationSettings>().executable
        )
      },
      input = save.text,
      timeout = formatterTimeout
    )
    when (val result = execute(run)) {
      is FormatterResult.Formatted -> if (result.text != save.text) {
        edtWriteAction {
          if (document.modificationStamp == save.modificationStamp) {
            executeCommand(
              project = project,
              name = "Reformat with kotlinformat"
            ) {
              document.setText(result.text)
            }
          }
        }
      }
      is FormatterResult.Failed -> log.info("kotlinformat did not format ${save.file} on save: ${result.message}")
      FormatterResult.Cancelled -> Unit
    }
  }

  private fun saveToFormat(
    project: Project,
    document: Document
  ): Save? {
    val file = FileDocumentManager
      .getInstance()
      .getFile(document)
      ?: return null
    val path = file
      .toNioPathOrNull()
      ?: return null
    return when {
      isEnabledFor(
        file = file,
        mode = project
          .service<ProjectSettings>()
          .mode
      ) -> Save(
        file = path,
        text = document.text,
        modificationStamp = document.modificationStamp
      )
      else -> null
    }
  }

  private suspend fun execute(
    run: FormatterRun
  ): FormatterResult = coroutineScope {
    val result = async(Dispatchers.IO) {
      run.execute()
    }
    try {
      result.await()
    } catch (e: CancellationException) {
      run.cancel()
      throw e
    }
  }

  private class Save(
    val file: Path,
    val text: String,
    val modificationStamp: Long
  )
}

private val log = logger<KotlinformatActionOnSave>()
