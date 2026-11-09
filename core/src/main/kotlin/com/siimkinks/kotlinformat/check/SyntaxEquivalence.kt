package com.siimkinks.kotlinformat.check

import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.layout.kdocContent
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.TreeUtil
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtExpression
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
    val annotationComments = mutableListOf<String>()
    fun visit(node: ASTNode) {
      val type = node.elementType
      val braced = node.bracedBranchStatement()
      when {
        braced != null -> {
          generateSequence(node.firstChildNode, ASTNode::getTreeNext)
            .filter(ASTNode::isCommentNextToAnnotation)
            .forEach(::visit)
          visit(braced)
        }
        type == TokenType.WHITE_SPACE || node.isTrailingComma() -> Unit
        node.isCommentNextToAnnotation() -> annotationComments += node.text.trim().collapseWhitespace()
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
    return result + annotationComments.sorted()
  }
}

/** Layout may move a `//` comment from the end of an annotation's line to the line above it. */
private fun ASTNode.isCommentNextToAnnotation(): Boolean {
  if (elementType != KtTokens.EOL_COMMENT) return false
  return sequenceOf(
    generateSequence(TreeUtil.prevLeaf(this), TreeUtil::prevLeaf),
    generateSequence(TreeUtil.nextLeaf(this), TreeUtil::nextLeaf)
  ).any { leaves ->
    val code = leaves.firstOrNull { it.elementType != TokenType.WHITE_SPACE && it.elementType !in KtTokens.COMMENTS }
    PsiTreeUtil.getParentOfType(code?.psi, KtAnnotationEntry::class.java) != null
  }
}

/** The statement of a single-statement `{ … }` `if` branch, which layout may add braces around. */
private fun ASTNode.bracedBranchStatement(): ASTNode? {
  if (elementType != KtNodeTypes.BLOCK) return null
  val container = treeParent?.elementType
  if (container != KtNodeTypes.THEN && container != KtNodeTypes.ELSE) return null
  val inner = generateSequence(firstChildNode, ASTNode::getTreeNext)
    .filterNot { it.elementType == TokenType.WHITE_SPACE || it.elementType in braces || it.isCommentNextToAnnotation() }
    .toList()
  return inner.singleOrNull()?.takeIf { it.elementType !in KtTokens.COMMENTS && it.psi is KtExpression }
}

/** Trailing commas follow `FormatConfig.trailingCommas` and never change meaning. */
private fun ASTNode.isTrailingComma(): Boolean {
  if (elementType != KtTokens.COMMA) return false
  val next = generateSequence(treeNext, ASTNode::getTreeNext).firstOrNull {
    it.elementType != TokenType.WHITE_SPACE && it.elementType !in KtTokens.COMMENTS
  }
  return next == null || next.elementType in listClosers || next.elementType == KtTokens.SEMICOLON
}

private val braces = setOf(KtTokens.LBRACE, KtTokens.RBRACE)

private val listClosers = setOf(KtTokens.RPAR, KtTokens.GT, KtTokens.RBRACKET, KtTokens.ARROW)
