package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import com.intellij.ide.actionsOnSave.impl.ActionsOnSaveManager
import com.intellij.notification.Notification
import com.intellij.notification.Notifications
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.PlatformTestUtil
import com.intellij.testFramework.PsiTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl
import com.intellij.util.messages.MessageBusConnection
import kotlin.io.path.readText

class KotlinformatActionOnSaveTest : BasePlatformTestCase() {
  private lateinit var root: VirtualFile

  override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()

  override fun setUp() {
    super.setUp()
    root = myFixture.tempDirFixture.findOrCreateDir("project")
    PsiTestUtil.addContentRoot(module, root)
  }

  override fun tearDown() {
    try {
      PsiTestUtil.removeContentEntry(module, root)
      project
        .service<ProjectSettings>()
        .loadState(ProjectSettings.State())
    } finally {
      super.tearDown()
    }
  }

  fun testSavingFormatsTheFileWhenTheSettingAndTheModeSay() {
    val input = "fun  main( ){println(\"x\")}"
    val syntaxError = "fun main( {println(\"x\")}"
    val cases = mapOf(
      "on, always" to Setup(
        formatOnSave = true,
        mode = FormattingMode.ALWAYS,
        configFile = false,
        text = input
      ),
      "on, automatic, config file" to Setup(
        formatOnSave = true,
        mode = FormattingMode.AUTOMATIC,
        configFile = true,
        text = input
      ),
      "off, always" to Setup(
        formatOnSave = false,
        mode = FormattingMode.ALWAYS,
        configFile = false,
        text = input
      ),
      "on, never, config file" to Setup(
        formatOnSave = true,
        mode = FormattingMode.NEVER,
        configFile = true,
        text = input
      ),
      "on, automatic, no config file" to Setup(
        formatOnSave = true,
        mode = FormattingMode.AUTOMATIC,
        configFile = false,
        text = input
      ),
      "on, always, syntax error" to Setup(
        formatOnSave = true,
        mode = FormattingMode.ALWAYS,
        configFile = false,
        text = syntaxError
      )
    )
    val formatted = """
      |fun main() {
      |  println("x")
      |}
      |
    """.trimMargin()

    assertThat(
      cases
        .entries
        .withIndex()
        .associate { (index, case) ->
          case.key to save(
            directory = "case$index",
            setup = case.value
          )
        }
    )
    .isEqualTo(
      mapOf(
        "on, always" to Saved(formatted),
        "on, automatic, config file" to Saved(formatted),
        "off, always" to Saved(input),
        "on, never, config file" to Saved(input),
        "on, automatic, no config file" to Saved(input),
        "on, always, syntax error" to Saved(syntaxError)
      )
    )
  }

  private fun save(directory: String, setup: Setup): Saved {
    val files = myFixture.tempDirFixture
    files.findOrCreateDir("project/$directory/.git")
    if (setup.configFile) {
      files.createFile(
        "project/$directory/.kotlinformat",
        "# The defaults\n"
      )
    }
    project
      .service<ProjectSettings>()
      .apply {
        mode = setup.mode
        formatOnSave = setup.formatOnSave
      }
    val file = files.createFile("project/$directory/Main.kt", "")
    val documents = FileDocumentManager.getInstance()
    val document = documents.getDocument(file)!!
    WriteCommandAction.runWriteCommandAction(project) {
      document.setText(setup.text)
    }
    val notifications = mutableListOf<String>()
    val listener = object : Notifications {
      override fun notify(notification: Notification) {
        notifications += notification.content
      }
    }
    val connections = listOf(
      project.messageBus.connect(),
      ApplicationManager
        .getApplication()
        .messageBus
        .connect()
    )
    try {
      connections.forEach { it.subscribe(Notifications.TOPIC, listener) }
      documents.saveAllDocuments()
      val actionsOnSave = ActionsOnSaveManager.getInstance(project)
      PlatformTestUtil.waitWithEventsDispatching(
        "Actions on save did not finish",
        { !actionsOnSave.hasPendingActions() },
        60
      )
    } finally {
      connections.forEach(MessageBusConnection::disconnect)
    }
    return Saved(
      document = document.text,
      unsaved = documents.isDocumentUnsaved(document),
      disk = file
        .toNioPath()
        .readText(),
      notifications = notifications
    )
  }

  private class Setup(
    val formatOnSave: Boolean,
    val mode: FormattingMode,
    val configFile: Boolean,
    val text: String
  )

  private data class Saved(
    val document: String,
    val unsaved: Boolean,
    val disk: String,
    val notifications: List<String>
  ) {
    constructor(text: String) : this(
      document = text,
      unsaved = false,
      disk = text,
      notifications = emptyList()
    )
  }
}
