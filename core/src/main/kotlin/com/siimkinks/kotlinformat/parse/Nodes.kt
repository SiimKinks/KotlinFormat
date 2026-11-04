package com.siimkinks.kotlinformat.parse

import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment

/** All comments under this node, including leaf comments that `PsiTreeUtil.collectElements` skips. */
internal fun ASTNode.comments(): List<ASTNode> {
  val result = mutableListOf<ASTNode>()
  fun visit(node: ASTNode) {
    if (node.psi is PsiComment) {
      result += node
      return
    }
    var child = node.firstChildNode
    while (child != null) {
      visit(child)
      child = child.treeNext
    }
  }
  visit(this)
  return result
}
