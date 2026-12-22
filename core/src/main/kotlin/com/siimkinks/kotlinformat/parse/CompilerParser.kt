package com.siimkinks.kotlinformat.parse

import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.NodeFactory
import com.siimkinks.kotlinformat.syntax.NodeSeed
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.isTrivia
import org.jetbrains.kotlin.cli.common.environment.setIdeaIoUseFallback
import org.jetbrains.kotlin.cli.jvm.compiler.setupIdeaStandaloneExecution
import org.jetbrains.kotlin.com.intellij.core.CoreApplicationEnvironment
import org.jetbrains.kotlin.com.intellij.core.CoreProjectEnvironment
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement
import org.jetbrains.kotlin.com.intellij.psi.PsiFileFactory
import org.jetbrains.kotlin.com.intellij.psi.SingleRootFileViewProvider
import org.jetbrains.kotlin.com.intellij.psi.impl.PsiFileFactoryImpl
import org.jetbrains.kotlin.com.intellij.testFramework.LightVirtualFile
import org.jetbrains.kotlin.idea.KotlinFileType
import org.jetbrains.kotlin.idea.KotlinLanguage
import org.jetbrains.kotlin.parsing.KotlinParserDefinition

/**
 * The Kotlin compiler's whole parser, PSI included. It is slow to start and to run, so it only reads sources that
 * [KotlinParser] could not: it words syntax errors the way the compiler does, and it parses nested blocks one by one,
 * which takes less stack.
 */
internal object CompilerParser {
  private val fileFactory by lazy {
    setIdeaIoUseFallback()
    setupIdeaStandaloneExecution()
    val application = CoreApplicationEnvironment(
      Disposer.newDisposable("kotlinformat application"),
      false
    )
    application.registerFileType(KotlinFileType.INSTANCE, "kt")
    application.registerFileType(KotlinFileType.INSTANCE, "kts")
    application.registerParserDefinition(KotlinParserDefinition())
    val project = CoreProjectEnvironment(
      Disposer.newDisposable("kotlinformat project"),
      application
    )
    .project
    PsiFileFactory.getInstance(project) as PsiFileFactoryImpl
  }

  @Synchronized
  fun parse(source: String, isScript: Boolean): KtFile {
    val root = parseToPsi(
      source = source,
      isScript = isScript
    )
    root.firstError()
      ?.let {
        throw ParseError(
          offset = it.textOffset,
          description = it.errorDescription
        )
      }
    val seed = NodeSeed(source)
    seed.type = root.elementType
    val file = KtFile(
      seed = seed,
      isScript = isScript
    )
    file.copyChildren(
      original = root,
      seed = seed
    )
    return file
  }

  fun parseToPsi(source: String, isScript: Boolean): ASTNode {
    val file = LightVirtualFile(
      when {
        isScript -> "Input.kts"
        else -> "Input.kt"
      },
      KotlinFileType.INSTANCE,
      source
    )
    SingleRootFileViewProvider.doNotCheckFileSizeLimit(file)
    return checkNotNull(
      fileFactory.trySetupPsiForFile(file, KotlinLanguage.INSTANCE, false, false)
    )
    .node
  }

  private fun SyntaxNode.copyChildren(
    original: ASTNode,
    seed: NodeSeed
  ) {
    var child = original.firstChildNode
    while (child != null) {
      seed.type = child.elementType
      seed.start = child.startOffset
      val isLeaf = isTrivia(child.elementType) ||
          (child.firstChildNode == null && child.textLength > 0)
      val copy = when {
        isLeaf -> NodeFactory.leaf(seed)
        else -> NodeFactory.element(seed)
      }
      append(copy)
      if (isLeaf) {
        copy.finish(child.startOffset + child.textLength)
      } else {
        copy.copyChildren(
          original = child,
          seed = seed
        )
      }
      child = child.treeNext
    }
    finish(original.startOffset + original.textLength)
  }

  private fun ASTNode.firstError(): PsiErrorElement? {
    (psi as? PsiErrorElement)?.let {
      return it
    }
    var child = firstChildNode
    while (child != null) {
      child
        .firstError()
        ?.let {
          return it
        }
      child = child.treeNext
    }
    return null
  }
}
