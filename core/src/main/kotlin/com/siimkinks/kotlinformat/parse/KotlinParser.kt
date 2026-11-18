package com.siimkinks.kotlinformat.parse

import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.cli.common.environment.setIdeaIoUseFallback
import org.jetbrains.kotlin.cli.jvm.compiler.setupIdeaStandaloneExecution
import org.jetbrains.kotlin.com.intellij.core.CoreApplicationEnvironment
import org.jetbrains.kotlin.com.intellij.core.CoreProjectEnvironment
import org.jetbrains.kotlin.com.intellij.lang.ASTFactory
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.lang.LanguageASTFactory
import org.jetbrains.kotlin.com.intellij.lang.PsiBuilderFactory
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.openapi.util.Key
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiFileFactory
import org.jetbrains.kotlin.com.intellij.psi.SingleRootFileViewProvider
import org.jetbrains.kotlin.com.intellij.psi.impl.PsiFileFactoryImpl
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.CompositeElement
import org.jetbrains.kotlin.com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.com.intellij.psi.tree.IFileElementType
import org.jetbrains.kotlin.com.intellij.testFramework.LightVirtualFile
import org.jetbrains.kotlin.idea.KotlinFileType
import org.jetbrains.kotlin.idea.KotlinLanguage
import org.jetbrains.kotlin.parsing.KotlinParserDefinition
import org.jetbrains.kotlin.parsing.parseEagerly
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.parsing.KotlinParser as CompilerParser

internal class KotlinParser : AutoCloseable {
  private val disposable = Disposer.newDisposable("kotlinformat")

  private val fileFactory = PsiFileFactory.getInstance(
    CoreProjectEnvironment(disposable, application).project
  ) as PsiFileFactoryImpl

  fun parse(
    source: String,
    isScript: Boolean = false,
    indexed: Boolean = false
  ): KtFile {
    val file = file(
      source = source,
      isScript = isScript,
      lazy = false
    )
    val parsed = try {
      file.findError(indexed) == null
    } catch (_: StackOverflowError) {
      false
    }
    if (parsed) return file
    val lazyFile = file(
      source = source,
      isScript = isScript,
      lazy = true
    )
    val error = lazyFile
      .findError(indexed)
      ?: return lazyFile
    throw ParseError(
      offset = error.textOffset,
      description = error.errorDescription
    )
  }

  private fun file(
    source: String,
    isScript: Boolean,
    lazy: Boolean
  ): KtFile {
    val virtualFile = LightVirtualFile(
      when {
        isScript -> "Input.kts"
        else -> "Input.kt"
      },
      KotlinFileType.INSTANCE,
      source
    )
    SingleRootFileViewProvider.doNotCheckFileSizeLimit(virtualFile)
    if (lazy) virtualFile.putUserData(lazyKey, true)
    return fileFactory.trySetupPsiForFile(
      virtualFile,
      KotlinLanguage.INSTANCE,
      false,
      false
    ) as KtFile
  }

  private fun KtFile.findError(indexed: Boolean) = when {
    indexed -> indexOrFirstError()
    else -> firstError()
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
  CoreApplicationEnvironment(
    Disposer.newDisposable("kotlinformat application"),
    false
  )
  .apply {
    registerFileType(KotlinFileType.INSTANCE, "kt")
    registerFileType(KotlinFileType.INSTANCE, "kts")
    registerParserDefinition(EagerParserDefinition())
    addExplicitExtension(
      LanguageASTFactory.INSTANCE,
      KotlinLanguage.INSTANCE,
      EagerAstFactory
    )
  }
}

private val lazyKey = Key.create<Boolean>("kotlinformat.lazyParse")

private class EagerParserDefinition : KotlinParserDefinition() {
  override fun getFileNodeType(): IFileElementType = EagerFileElementType
}

private object EagerFileElementType : IFileElementType("kotlinformat.FILE", KotlinLanguage.INSTANCE) {
  override fun doParseContents(
    chameleon: ASTNode,
    psi: PsiElement
  ): ASTNode {
    val file = psi.containingFile
    val builder = PsiBuilderFactory
      .getInstance()
      .createBuilder(
        psi.project,
        chameleon,
        null,
        language,
        chameleon.chars
      )
    if (file.viewProvider.virtualFile.getUserData(lazyKey) == true) {
      return CompilerParser
        .parse(builder, file)
        .firstChildNode
    }
    parseEagerly(
      builder = builder,
      isScript = file.name.endsWith(".kts")
    )
    return builder.treeBuilt.firstChildNode
  }
}

private object EagerAstFactory : ASTFactory() {
  override fun createComposite(
    type: IElementType
  ): CompositeElement? = when (type) {
    KtNodeTypes.LAMBDA_EXPRESSION -> KtLambdaExpression(null)
    else -> null
  }
}
