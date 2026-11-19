package com.siimkinks.kotlinformat.intellij

import com.intellij.ide.actionsOnSave.ActionOnSaveBackedByOwnConfigurable
import com.intellij.ide.actionsOnSave.ActionOnSaveContext
import com.intellij.ide.actionsOnSave.ActionOnSaveInfo
import com.intellij.ide.actionsOnSave.ActionOnSaveInfoProvider
import com.intellij.openapi.components.service
import com.intellij.ui.components.ActionLink

internal class KotlinformatOnSaveInfoProvider : ActionOnSaveInfoProvider() {
  override fun getActionOnSaveInfos(
    context: ActionOnSaveContext
  ): Collection<ActionOnSaveInfo> = listOf(FormatOnSaveInfo(context))

  override fun getSearchableOptions(): Collection<String> = listOf(NAME)

  private class FormatOnSaveInfo(
    context: ActionOnSaveContext
  ) : ActionOnSaveBackedByOwnConfigurable<KotlinformatConfigurable>(
    context,
    CONFIGURABLE_ID,
    KotlinformatConfigurable::class.java
  ) {
    override fun getActionOnSaveName(): String = NAME

    override fun isActionOnSaveEnabledAccordingToStoredState(): Boolean = project
      .service<ProjectSettings>()
      .formatOnSave

    override fun isActionOnSaveEnabledAccordingToUiState(
      configurable: KotlinformatConfigurable
    ): Boolean = configurable.formatOnSave.isSelected

    override fun setActionOnSaveEnabled(
      configurable: KotlinformatConfigurable,
      enabled: Boolean
    ) {
      configurable.formatOnSave.isSelected = enabled
    }

    override fun getActionLinks(): List<ActionLink> = listOf(createGoToPageInSettingsLink(CONFIGURABLE_ID))
  }
}

private const val NAME = "Format with kotlinformat"

private const val CONFIGURABLE_ID = "com.siimkinks.kotlinformat"
