package com.siimkinks.kotlinformat.parse

import org.jetbrains.kotlin.cli.common.environment.setIdeaIoUseFallback
import org.jetbrains.kotlin.cli.jvm.compiler.setupIdeaStandaloneExecution
import org.jetbrains.kotlin.com.intellij.core.CoreApplicationEnvironment
import org.jetbrains.kotlin.com.intellij.core.CoreProjectEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement
import org.jetbrains.kotlin.com.intellij.psi.PsiFileFactory
import org.jetbrains.kotlin.com.intellij.psi.SingleRootFileViewProvider
import org.jetbrains.kotlin.com.intellij.psi.impl.PsiFileFactoryImpl
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.com.intellij.testFramework.LightVirtualFile
import org.jetbrains.kotlin.idea.KotlinFileType
import org.jetbrains.kotlin.idea.KotlinLanguage
import org.jetbrains.kotlin.parsing.KotlinParserDefinition
import org.jetbrains.kotlin.psi.KtFile

internal class KotlinParser : AutoCloseable {
  private val disposable = Disposer.newDisposable("kotlinformat")
  private val fileFactory = PsiFileFactory.getInstance(
    CoreProjectEnvironment(disposable, application).project
  ) as PsiFileFactoryImpl

  fun parse(source: String, isScript: Boolean = false): KtFile {
    val virtualFile = LightVirtualFile(
      when {
        isScript -> "Input.kts"
        else -> "Input.kt"
      },
      KotlinFileType.INSTANCE,
      source
    )
    SingleRootFileViewProvider.doNotCheckFileSizeLimit(virtualFile)
    val file = fileFactory.trySetupPsiForFile(virtualFile, KotlinLanguage.INSTANCE, false, false) as KtFile
    val error = PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)
    if (error != null) {
      throw ParseError(
        offset = error.textOffset,
        description = error.errorDescription
      )
    }
    return file
  }

  override fun close() {
    Disposer.dispose(disposable)
  }
}

internal class ParseError(
  val offset: Int,
  val description: String
) : RuntimeException(description)

private val application by lazy {
  setIdeaIoUseFallback()
  setupIdeaStandaloneExecution()
  CoreApplicationEnvironment(Disposer.newDisposable("kotlinformat application"), false).apply {
    registerFileType(KotlinFileType.INSTANCE, "kt")
    registerFileType(KotlinFileType.INSTANCE, "kts")
    registerParserDefinition(KotlinParserDefinition())
  }
}
