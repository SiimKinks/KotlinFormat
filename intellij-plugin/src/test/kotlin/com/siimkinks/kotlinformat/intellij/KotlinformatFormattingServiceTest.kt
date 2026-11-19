package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.components.service
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.fixtures.TempDirTestFixture
import com.intellij.testFramework.fixtures.impl.TempDirTestFixtureImpl

class KotlinformatFormattingServiceTest : BasePlatformTestCase() {
  override fun createTempDirTestFixture(): TempDirTestFixture = TempDirTestFixtureImpl()

  override fun tearDown() {
    try {
      project
        .service<ProjectSettings>()
        .loadState(ProjectSettings.State())
    } finally {
      super.tearDown()
    }
  }

  fun testReformatCodeFormatsWithKotlinformatWhenTheModeSays() {
    val cases = mapOf(
      "never, config file" to Setup(
        mode = FormattingMode.NEVER,
        configFile = true
      ),
      "automatic, no config file" to Setup(
        mode = FormattingMode.AUTOMATIC,
        configFile = false
      ),
      "automatic, config file" to Setup(
        mode = FormattingMode.AUTOMATIC,
        configFile = true
      ),
      "always, no config file" to Setup(
        mode = FormattingMode.ALWAYS,
        configFile = false
      )
    )
    val input = "fun  main( ){println(\"x\")}"
    val formattedByKotlinformat = """
      |fun main() {
      |  println("x")
      |}
      |
    """.trimMargin()
    val formattedByTheIde = """
      |fun main() {
      |    println("x")
      |}
    """.trimMargin()

    assertThat(
      cases
        .entries
        .withIndex()
        .associate { (index, case) ->
          case.key to reformat(
            directory = "case$index",
            setup = case.value,
            text = input
          )
        }
    )
    .isEqualTo(
      mapOf(
        "never, config file" to formattedByTheIde,
        "automatic, no config file" to formattedByTheIde,
        "automatic, config file" to formattedByKotlinformat,
        "always, no config file" to formattedByKotlinformat
      )
    )
  }

  fun testReformatCodeAppliesTheConfigFileOfTheFile() {
    myFixture.tempDirFixture.findOrCreateDir(".git")
    myFixture.addFileToProject(".kotlinformat", "indent = 4\n")
    myFixture.configureByText("Main.kt", "fun  main( ){println(\"x\")}")

    myFixture.performEditorAction(IdeActions.ACTION_EDITOR_REFORMAT)

    assertThat(myFixture.editor.document.text).isEqualTo(
      """
        |fun main() {
        |    println("x")
        |}
        |
      """.trimMargin()
    )
  }

  fun testSyntaxErrorLeavesTextUnchanged() {
    project
      .service<ProjectSettings>()
      .mode = FormattingMode.ALWAYS
    val text = "fun main( {println(\"x\")}"
    myFixture.configureByText("Main.kt", text)

    myFixture.performEditorAction(IdeActions.ACTION_EDITOR_REFORMAT)

    assertThat(myFixture.editor.document.text)
      .isEqualTo(text)
  }

  private fun reformat(
    directory: String,
    setup: Setup,
    text: String
  ): String {
    myFixture.tempDirFixture.findOrCreateDir("$directory/.git")
    if (setup.configFile) {
      myFixture.addFileToProject("$directory/.kotlinformat", "# The defaults\n")
    }
    project
      .service<ProjectSettings>()
      .mode = setup.mode
    myFixture.configureFromExistingVirtualFile(
      myFixture
        .addFileToProject("$directory/Main.kt", text)
        .virtualFile
    )
    myFixture.performEditorAction(IdeActions.ACTION_EDITOR_REFORMAT)
    return myFixture.editor.document.text
  }

  private class Setup(
    val mode: FormattingMode,
    val configFile: Boolean
  )
}
