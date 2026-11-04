package com.siimkinks.kotlinformat.check

import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.layout.kdocContent
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtFile

/**
 * Compares two parse trees with whitespace ignored. Comparing tree structure rather than tokens matters in Kotlin,
 * where a line break can split one expression into two statements (`a +\n b` vs `a\n+ b`).
 */
internal object SyntaxEquivalence {
  fun firstDifference(expected: KtFile, actual: KtFile): String? {
    val expectedNodes = flatten(expected.node)
    val actualNodes = flatten(actual.node)
    val index = expectedNodes.indices.firstOrNull { it >= actualNodes.size || expectedNodes[it] != actualNodes[it] }
      ?: when {
        actualNodes.size > expectedNodes.size -> expectedNodes.size
        else -> return null
      }
    return "node #$index: expected ${expectedNodes.getOrNull(index)} but was ${actualNodes.getOrNull(index)}"
  }

  private fun flatten(root: ASTNode): List<String> {
    val result = mutableListOf<String>()
    fun visit(node: ASTNode) {
      val type = node.elementType
      when {
        type == TokenType.WHITE_SPACE || node.isTrailingComma() -> Unit
        type == KtTokens.DOC_COMMENT -> result += "$type:${kdocContent(node.text).trim().collapseWhitespace()}"
        type in KtTokens.COMMENTS -> result += "$type:${node.text.trim().collapseWhitespace()}"
        node.firstChildNode == null -> result += "$type:${node.text}"
        else -> {
          result += "$type("
          var child = node.firstChildNode
          while (child != null) {
            visit(child)
            child = child.treeNext
          }
          result += ")"
        }
      }
    }
    visit(root)
    return result
  }

}

/** Trailing commas follow `FormatConfig.trailingCommas` and never change meaning. */
private fun ASTNode.isTrailingComma(): Boolean {
  if (elementType != KtTokens.COMMA) return false
  val next = generateSequence(treeNext, ASTNode::getTreeNext).firstOrNull {
    it.elementType != TokenType.WHITE_SPACE && it.elementType !in KtTokens.COMMENTS
  }
  return next == null || next.elementType in listClosers
}

private val listClosers = setOf(KtTokens.RPAR, KtTokens.GT, KtTokens.RBRACKET, KtTokens.ARROW)
