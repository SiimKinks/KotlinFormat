package com.siimkinks.kotlinformat.parse

import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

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

internal fun ASTNode.rawStringTrim(): String? {
  val string = psi as? KtStringTemplateExpression ?: return null
  if (!string.text.startsWith("\"\"\"")) return null
  val qualified = string.parent as? KtDotQualifiedExpression ?: return null
  if (qualified.receiverExpression != string) return null
  val call = qualified.selectorExpression as? KtCallExpression ?: return null
  val name = call.calleeExpression?.text
  val plain = call.valueArgumentList?.arguments.isNullOrEmpty() && call.lambdaArguments.isEmpty() &&
    call.typeArgumentList == null
  return name.takeIf { plain && (it == "trimIndent" || it == "trimMargin") }
}
