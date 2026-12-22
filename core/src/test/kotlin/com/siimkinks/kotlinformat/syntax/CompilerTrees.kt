package com.siimkinks.kotlinformat.syntax

import com.siimkinks.kotlinformat.parse.CompilerParser
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import java.io.File

/** Prints the compiler's tree of every Kotlin file under a directory for `rust/examples/compare_trees.rs`. */
fun main(args: Array<String>) {
  val directory = File(args.single())
  directory
    .walkTopDown()
    .filter { it.isFile && it.extension in setOf("kt", "kts") }
    .sorted()
    .forEach { file ->
      val root = CompilerParser.parseToPsi(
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
