package com.siimkinks.kotlinformat

import org.jetbrains.kotlin.cli.common.environment.setIdeaIoUseFallback
import org.jetbrains.kotlin.cli.jvm.compiler.setupIdeaStandaloneExecution
import org.jetbrains.kotlin.com.intellij.core.CoreApplicationEnvironment
import org.jetbrains.kotlin.com.intellij.core.CoreProjectEnvironment
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiFileFactory
import org.jetbrains.kotlin.com.intellij.psi.SingleRootFileViewProvider
import org.jetbrains.kotlin.com.intellij.psi.impl.PsiFileFactoryImpl
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.com.intellij.testFramework.LightVirtualFile
import org.jetbrains.kotlin.idea.KotlinFileType
import org.jetbrains.kotlin.idea.KotlinLanguage
import org.jetbrains.kotlin.parsing.KotlinParserDefinition
import java.io.File

/** Prints the compiler's tree of every Kotlin file under a directory for `rust/examples/compare_trees.rs`. */
public fun main(args: Array<String>) {
  val directory = File(args.single())
  val parser = parser()
  directory
    .walkTopDown()
    .filter { it.isFile && it.extension in setOf("kt", "kts") }
    .sorted()
    .forEach { file ->
      val root = parser.parse(
        source = file
          .readText()
          .removePrefix("\uFEFF")
          .replace("\r\n", "\n"),
        isScript = file.extension == "kts"
      )
      val tree = when {
        PsiTreeUtil.hasErrorElements(root.psi) -> "ERR"
        else -> nodes(root)
          .joinToString(" ")
      }
      println("${file.relativeTo(directory).invariantSeparatorsPath}\t$tree")
    }
}

private fun parser(): PsiFileFactoryImpl {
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
  return PsiFileFactory.getInstance(project) as PsiFileFactoryImpl
}

private fun PsiFileFactoryImpl.parse(
  source: String,
  isScript: Boolean
): ASTNode {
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
    trySetupPsiForFile(file, KotlinLanguage.INSTANCE, false, false)
  )
  .node
}

private fun nodes(
  parent: ASTNode
): Sequence<String> = generateSequence(parent.firstChildNode, ASTNode::getTreeNext).flatMap { node ->
  val range = node.textRange
  when {
    node.psi is PsiComment -> sequenceOf("COMMENT:${range.startOffset}:${range.endOffset}")
    node.firstChildNode == null && node.textLength > 0 -> emptySequence()
    else -> sequenceOf("${node.elementType}:${range.startOffset}:${range.endOffset}") + nodes(node)
  }
}
