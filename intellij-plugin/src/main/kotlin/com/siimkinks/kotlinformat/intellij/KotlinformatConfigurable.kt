package com.siimkinks.kotlinformat.intellij

import com.intellij.openapi.components.service
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.BoundConfigurable
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogPanel
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.bind
import com.intellij.ui.dsl.builder.bindSelected
import com.intellij.ui.dsl.builder.bindText
import com.intellij.ui.dsl.builder.panel

internal class KotlinformatConfigurable(private val project: Project) : BoundConfigurable("kotlinformat") {
  lateinit var formatOnSave: JBCheckBox
    private set

  override fun createPanel(): DialogPanel = panel {
    buttonsGroup("Format Kotlin files with kotlinformat:") {
      row {
        radioButton(
          text = "When a .kotlinformat file applies to them",
          value = FormattingMode.AUTOMATIC
        )
        .comment("The nearest .kotlinformat file in the file's directory or its parents, up to the Git repository root")
      }
      row {
        radioButton(
          text = "Always",
          value = FormattingMode.ALWAYS
        )
      }
      row {
        radioButton(
          text = "Never",
          value = FormattingMode.NEVER
        )
      }
    }
    .bind(project.service<ProjectSettings>()::mode)
    row {
      formatOnSave = checkBox("Format on save")
        .bindSelected(project.service<ProjectSettings>()::formatOnSave)
        .comment(
          "Formats the files chosen above when the IDE saves them. A file kotlinformat cannot format is saved as it is."
        )
        .component
    }
    row("Executable:") {
      textFieldWithBrowseButton(
        FileChooserDescriptorFactory
          .createSingleFileNoJarsDescriptor()
          .withTitle("Select kotlinformat Executable")
      )
      .bindText(service<ApplicationSettings>()::executable)
      .align(AlignX.FILL)
      .comment(
        "Leave empty to use the bundled kotlinformat ${bundledVersion().orEmpty()}. The executable applies to all " +
            "projects on this computer."
      )
    }
  }
}
