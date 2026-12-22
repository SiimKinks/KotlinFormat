package com.siimkinks.kotlinformat.parse

import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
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

internal inline fun ASTNode.forEachInPreOrder(
  action: (ASTNode) -> Unit
) {
  var node: ASTNode = this
  while (true) {
    action(node)
    node = node
      .firstChildNode
      ?: run {
        var current = node
        while (current !== this) {
          current.treeNext?.let {
            return@run it
          }
          current = current.treeParent
        }
        return
      }
  }
}

internal fun ASTNode.leaves(): Sequence<ASTNode> = generateSequence(firstLeaf()) { leaf ->
  generateSequence(leaf, ASTNode::getTreeParent)
    .takeWhile { it != this }
    .firstNotNullOfOrNull(ASTNode::getTreeNext)
    ?.firstLeaf()
}

private fun ASTNode.firstLeaf() = generateSequence(
  this,
  ASTNode::getFirstChildNode
)
.last()

internal fun ASTNode.compactText(): String {
  val text = StringBuilder()
  var afterWord = false

  fun visit(node: ASTNode) {
    when {
      node.firstChildNode != null -> {
        var child = node.firstChildNode
        while (child != null) {
          visit(child)
          child = child.treeNext
        }
      }
      node.psi is PsiWhiteSpace || node.textLength == 0 -> Unit
      else -> {
        val word = node.elementType == KtTokens.IDENTIFIER ||
            node.elementType is KtKeywordToken
        if (afterWord && word) text.append(' ')
        text.append(node.text)
        afterWord = word
      }
    }
  }
  visit(this)
  return text.toString()
}

/** Two or more infix function calls in a row, as in `SELECT FROM BOOK LIMIT 10`, unless all of them are `to`. */
internal fun KtExpression?.isInfixChain(): Boolean {
  val operators = generateSequence(this as? KtBinaryExpression) { it.left as? KtBinaryExpression }
    .takeWhile { it.operationToken == KtTokens.IDENTIFIER }
    .map { it.operationReference.getReferencedName() }
    .toList()
  return operators.size > 1 && operators.any { it != "to" }
}

internal fun ASTNode.rawStringTrim(): String? {
  val string = psi as? KtStringTemplateExpression ?: return null
  if (!string.text.startsWith("\"\"\"")) return null
  val qualified = string.parent as? KtDotQualifiedExpression ?: return null
  if (qualified.receiverExpression != string) return null
  val call = qualified.selectorExpression as? KtCallExpression ?: return null
  val name = call.calleeExpression?.text
  val plain = call
        .valueArgumentList
        ?.arguments
        .isNullOrEmpty() &&
      call.lambdaArguments.isEmpty() &&
      call.typeArgumentList == null
  return name.takeIf { plain && (it == "trimIndent" || it == "trimMargin") }
}
