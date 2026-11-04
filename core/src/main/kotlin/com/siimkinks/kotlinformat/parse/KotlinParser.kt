package com.siimkinks.kotlinformat.parse

import com.siimkinks.kotlinformat.FormatException
import org.jetbrains.kotlin.cli.common.environment.setIdeaIoUseFallback
import org.jetbrains.kotlin.cli.extensionsStorage
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtPsiFactory

internal class KotlinParser : AutoCloseable {
  private val disposable = Disposer.newDisposable("kotlinformat")
  private val psiFactory: KtPsiFactory

  init {
    setIdeaIoUseFallback()
    val configuration = CompilerConfiguration()
    configuration.extensionsStorage = CompilerPluginRegistrar.ExtensionStorage()
    val environment = KotlinCoreEnvironment.createForProduction(
      projectDisposable = disposable,
      configuration = configuration,
      configFiles = EnvironmentConfigFiles.JVM_CONFIG_FILES
    )
    psiFactory = KtPsiFactory(environment.project, markGenerated = false)
  }

  fun parse(source: String, isScript: Boolean = false): KtFile {
    val file = psiFactory.createFile(
      fileName = when {
        isScript -> "Input.kts"
        else -> "Input.kt"
      },
      text = source
    )
    val error = PsiTreeUtil.findChildOfType(file, PsiErrorElement::class.java)
    if (error != null) {
      throw syntaxError(
        source = source,
        error = error
      )
    }
    return file
  }

  override fun close() {
    Disposer.dispose(disposable)
  }

  private fun syntaxError(source: String, error: PsiErrorElement): FormatException.SyntaxError {
    val offset = error.textOffset
    val lineStart = source.lastIndexOf('\n', startIndex = offset - 1) + 1
    return FormatException.SyntaxError(
      line = source
        .subSequence(0, offset)
        .count { it == '\n' } + 1,
      column = offset - lineStart + 1,
      description = error.errorDescription
    )
  }
}
