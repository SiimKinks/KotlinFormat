package com.siimkinks.kotlinformat.parse

import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtDotQualifiedExpression
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtStringTemplateExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.WhiteSpace
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.descendantsOfType
import com.siimkinks.kotlinformat.syntax.firstChild
import org.jetbrains.kotlin.lexer.KtKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens

/** All comments under this node. A KDoc is one comment. */
internal fun SyntaxNode.comments(): List<SyntaxNode> = descendantsOfType<Comment>()

internal fun SyntaxNode.leaves(): Sequence<SyntaxNode> = generateSequence(
  deepestFirstChild()
) { leaf ->
  generateSequence(leaf, SyntaxNode::parent)
    .takeWhile { it != this }
    .firstNotNullOfOrNull(SyntaxNode::nextSibling)
    ?.deepestFirstChild()
}

private fun SyntaxNode.deepestFirstChild() = generateSequence(
  this,
  SyntaxNode::firstChild
)
.last()

internal fun SyntaxNode.compactText(): String {
  val text = StringBuilder()
  var afterWord = false

  fun visit(node: SyntaxNode) {
    when {
      node.firstChild != null -> {
        var child = node.firstChild
        while (child != null) {
          visit(child)
          child = child.nextSibling
        }
      }
      node is WhiteSpace || node.textLength == 0 -> Unit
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
  var call = this as? KtBinaryExpression
  var calls = 0
  var onlyPairs = true
  while (call != null && call.operationToken == KtTokens.IDENTIFIER) {
    calls++
    onlyPairs = onlyPairs && call.operationReference.referencedName == "to"
    call = call.left as? KtBinaryExpression
  }
  return calls > 1 && !onlyPairs
}

internal fun SyntaxNode.rawStringTrim(): String? {
  val string = this as? KtStringTemplateExpression ?: return null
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
