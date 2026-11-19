package com.siimkinks.kotlinformat.intellij

import com.google.common.truth.Truth.assertThat
import com.intellij.configurationStore.deserialize
import com.intellij.configurationStore.serialize
import com.intellij.openapi.util.JDOMUtil
import org.junit.jupiter.api.Test

class SettingsTest {
  @Test
  fun `project mode survives saving and loading`() {
    assertThat(
      FormattingMode.entries.associateWith { mode ->
        val saved = save(
          ProjectSettings()
            .apply {
              this.mode = mode
            }
            .state
        )
        saved.xml to ProjectSettings()
          .apply {
            saved.state?.let(::loadState)
          }
          .mode
      }
    )
    .isEqualTo(
      mapOf(
        FormattingMode.AUTOMATIC to (null to FormattingMode.AUTOMATIC),
        FormattingMode.ALWAYS to (
          "<State>\n  <option name=\"mode\" value=\"ALWAYS\" />\n</State>" to FormattingMode.ALWAYS
        ),
        FormattingMode.NEVER to (
          "<State>\n  <option name=\"mode\" value=\"NEVER\" />\n</State>" to FormattingMode.NEVER
        )
      )
    )
  }

  @Test
  fun `format on save survives saving and loading`() {
    assertThat(
      listOf(false, true)
        .associateWith { formatOnSave ->
          val saved = save(
            ProjectSettings()
              .apply {
                this.formatOnSave = formatOnSave
              }
              .state
          )
          saved.xml to ProjectSettings()
            .apply {
              saved.state?.let(::loadState)
            }
            .formatOnSave
        }
    )
    .isEqualTo(
      mapOf(
        false to (null to false),
        true to ("<State>\n  <option name=\"formatOnSave\" value=\"true\" />\n</State>" to true)
      )
    )
  }

  @Test
  fun `executable survives saving and loading`() {
    assertThat(
      listOf(
        "",
        "/opt/kotlinformat/bin/kotlinformat",
        " /opt/kotlinformat/bin/kotlinformat "
      )
      .associateWith { executable ->
        val saved = save(
          ApplicationSettings()
            .apply {
              this.executable = executable
            }
            .state
        )
        saved.xml to ApplicationSettings()
          .apply {
            saved.state?.let(::loadState)
          }
          .executable
      }
    )
    .isEqualTo(
      mapOf(
        "" to (null to ""),
        "/opt/kotlinformat/bin/kotlinformat" to (
          "<State>\n  <option name=\"executable\" value=\"/opt/kotlinformat/bin/kotlinformat\" />\n</State>" to
              "/opt/kotlinformat/bin/kotlinformat"
        ),
        " /opt/kotlinformat/bin/kotlinformat " to (
          "<State>\n  <option name=\"executable\" value=\" /opt/kotlinformat/bin/kotlinformat \" />\n</State>" to
              " /opt/kotlinformat/bin/kotlinformat "
        )
      )
    )
  }

  private inline fun <reified S : Any> save(state: S): Saved<S> {
    val element = serialize(state)
    return Saved(
      xml = element?.let(JDOMUtil::write),
      state = element?.deserialize(S::class.java)
    )
  }

  private class Saved<S>(
    val xml: String?,
    val state: S?
  )
}
