package com.siimkinks.kotlinformat.intellij

import com.intellij.openapi.components.BaseState
import com.intellij.openapi.components.RoamingType
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.SimplePersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@Service(Service.Level.PROJECT)
@State(
  name = "KotlinformatProjectSettings",
  storages = [Storage("kotlinformat.xml")]
)
internal class ProjectSettings : SimplePersistentStateComponent<ProjectSettings.State>(State()) {
  var mode: FormattingMode
    get() = state.mode
    set(value) {
      state.mode = value
    }

  var formatOnSave: Boolean
    get() = state.formatOnSave
    set(value) {
      state.formatOnSave = value
    }

  class State : BaseState() {
    var mode by enum(FormattingMode.AUTOMATIC)
    var formatOnSave by property(false)
  }
}

@Service(Service.Level.APP)
@State(
  name = "KotlinformatApplicationSettings",
  storages = [
    Storage(
      value = "kotlinformat.xml",
      roamingType = RoamingType.DISABLED
    )
  ]
)
internal class ApplicationSettings : SimplePersistentStateComponent<ApplicationSettings.State>(State()) {
  var executable: String
    get() = state.executable.orEmpty()
    set(value) {
      state.executable = value.ifEmpty { null }
    }

  class State : BaseState() {
    var executable by string()
  }
}
