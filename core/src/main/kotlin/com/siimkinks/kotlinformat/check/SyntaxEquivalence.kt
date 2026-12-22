package com.siimkinks.kotlinformat.check

import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.layout.kdocContent
import com.siimkinks.kotlinformat.parse.isInfixChain
import com.siimkinks.kotlinformat.parse.rawStringTrim
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.TreeUtil
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtParenthesizedExpression

/**
 * Compares two parse trees with whitespace ignored. Comparing tree structure rather than tokens matters in Kotlin,
 * where a line break can split one expression into two statements (`a +\n b` vs `a\n+ b`).
 */
internal object SyntaxEquivalence {
  fun firstDifference(expected: KtFile, actual: KtFile): String? {
    val expectedNodes = flatten(expected.node)
    val actualNodes = flatten(actual.node)
    val index = expectedNodes
      .indices
      .firstOrNull { it >= actualNodes.size || expectedNodes[it] != actualNodes[it] }
      ?: when {
        actualNodes.size > expectedNodes.size -> expectedNodes.size
        else -> return null
      }
    return "node #$index: expected ${expectedNodes.getOrNull(index)} but was ${actualNodes.getOrNull(index)}"
  }

  private fun flatten(root: ASTNode): List<String> {
    val result = mutableListOf<String>()
    val annotationComments = mutableListOf<String>()
    val pooled = HashSet<ASTNode>()
    val pending = ArrayDeque<Any>()
    pending.addLast(root)
    while (pending.isNotEmpty()) {
      val node = when (val next = pending.removeLast()) {
        is String -> {
          result += next
          continue
        }
        else -> next as ASTNode
      }
      val type = node.elementType
      val braced = node.bracedBranchStatement()
      val infixParentheses = (node.psi as? KtParenthesizedExpression)?.expression.isInfixChain()
      val chainComments = node.ifChainComments()
      if (chainComments.isNotEmpty()) {
        pooled += chainComments
        chainComments
          .map(ASTNode::commentKey)
          .sortedDescending()
          .forEach(pending::addLast)
      }
      val children = when {
        pooled.isNotEmpty() &&
            chainComments.isEmpty() &&
            node in pooled -> emptyList()
        infixParentheses -> node
          .childNodes()
          .filterNot { it.elementType in parentheses }
          .toList()
        braced != null -> node
          .childNodes()
          .filter(ASTNode::isCommentNextToAnnotation)
          .toList() + braced
        type == TokenType.WHITE_SPACE || node.isTrailingComma() -> emptyList()
        node.isCommentNextToAnnotation() -> {
          annotationComments += node
            .text
            .trim()
            .collapseWhitespace()
          emptyList()
        }
        type in KtTokens.COMMENTS -> {
          result += node.commentKey()
          emptyList()
        }
        node.rawStringTrim() != null -> {
          result += "$type(${node.trimmedValue()}"
          node.childNodes()
            .filter { it.elementType != KtNodeTypes.LITERAL_STRING_TEMPLATE_ENTRY }
            .toList() + ")"
        }
        node.firstChildNode == null -> {
          result += "$type:${node.text}"
          emptyList()
        }
        else -> {
          result += "$type("
          val visited = mutableListOf<Any>()
          val deferred = mutableListOf<ASTNode>()
          for (child in node.childNodes()) {
            when {
              child.isCommentBeforeLogicalOperator() -> deferred += child
              else -> visited += child
            }
            if (child.elementType == KtNodeTypes.OPERATION_REFERENCE) {
              visited.addAll(deferred)
            }
          }
          visited += ")"
          visited
        }
      }
      for (index in children.lastIndex downTo 0) {
        pending.addLast(children[index])
      }
    }
    return result + annotationComments.sorted()
  }
}

private fun ASTNode.trimmedValue(): String {
  val text = generateSequence(firstChildNode, ASTNode::getTreeNext)
    .filter {
      it.elementType != KtTokens.OPEN_QUOTE &&
          it.elementType != KtTokens.CLOSING_QUOTE
    }
    .joinToString("") {
      when (it.elementType) {
        KtNodeTypes.LITERAL_STRING_TEMPLATE_ENTRY -> it.text
        else -> "\u0000"
      }
    }
  return when (rawStringTrim()) {
    "trimMargin" -> text.trimMargin()
    else -> text.trimIndent()
  }
}

private fun ASTNode.commentKey(): String = when (elementType) {
  KtTokens.DOC_COMMENT -> "$elementType:${kdocContent(text).trim().collapseWhitespace()}"
  else -> "$elementType:${text.trim().collapseWhitespace()}"
}

/** Layout breaks after `&&` and `||`, so a comment before one moves after it. */
private fun ASTNode.isCommentBeforeLogicalOperator(): Boolean {
  if (
    elementType !in KtTokens.COMMENTS ||
    treeParent?.elementType != KtNodeTypes.BINARY_EXPRESSION
  ) {
    return false
  }
  val operator = generateSequence(treeNext, ASTNode::getTreeNext)
    .firstOrNull { it.elementType == KtNodeTypes.OPERATION_REFERENCE }
    ?: return false
  return operator.firstChildNode?.elementType == KtTokens.ANDAND ||
      operator.firstChildNode?.elementType == KtTokens.OROR
}

/** Layout may move a `//` comment from the end of an annotation's line to the line above it. */
private fun ASTNode.isCommentNextToAnnotation(): Boolean =
    elementType == KtTokens.EOL_COMMENT &&
    sequenceOf(
      generateSequence(TreeUtil.prevLeaf(this), TreeUtil::prevLeaf),
      generateSequence(TreeUtil.nextLeaf(this), TreeUtil::nextLeaf)
    )
    .any { leaves ->
      val code = leaves.firstOrNull {
        it.elementType != TokenType.WHITE_SPACE &&
            it.elementType !in KtTokens.COMMENTS
      }
      PsiTreeUtil.getParentOfType(code?.psi, KtAnnotationEntry::class.java) != null
    }

/** The statement of a single-statement `{ … }` `if` branch, which layout may add braces around. */
private fun ASTNode.bracedBranchStatement(): ASTNode? {
  if (elementType != KtNodeTypes.BLOCK) return null
  val container = treeParent?.elementType
  if (container != KtNodeTypes.THEN && container != KtNodeTypes.ELSE) {
    return null
  }
  val inner = generateSequence(
    firstChildNode,
    ASTNode::getTreeNext
  )
  .filterNot {
    it.elementType == TokenType.WHITE_SPACE ||
        it.elementType in braces ||
        it.elementType in KtTokens.COMMENTS
  }
  .toList()
  return inner
    .singleOrNull()
    ?.takeIf { it.psi is KtExpression }
}

/**
 * Layout moves comments within an `if … else if … else` chain when it adds braces around its branches, so the comments
 * of a chain are compared as a set at its end.
 */
private fun ASTNode.ifChainComments(): List<ASTNode> {
  if (
    elementType != KtNodeTypes.IF ||
    treeParent?.elementType == KtNodeTypes.ELSE
  ) {
    return emptyList()
  }
  return generateSequence(this) { node ->
    node.childNodes()
      .firstOrNull { it.elementType == KtNodeTypes.ELSE }
      ?.childNodes()
      ?.singleOrNull { it.elementType == KtNodeTypes.IF }
  }
  .flatMap { node ->
    node.childNodes() +
        node.childNodes()
          .filter {
            it.elementType == KtNodeTypes.THEN ||
                it.elementType == KtNodeTypes.ELSE
          }
          .flatMap { container ->
            container.childNodes() +
                container
                  .childNodes()
                  .filter {
                    it.elementType == KtNodeTypes.BLOCK &&
                        it.bracedBranchStatement() != null
                  }
                  .flatMap(ASTNode::childNodes)
          }
  }
  .plus(listOfNotNull(endOfLineComment()))
  .filter {
    it.elementType in KtTokens.COMMENTS &&
        !it.isCommentNextToAnnotation()
  }
  .toList()
}

private fun ASTNode.endOfLineComment(): ASTNode? = treeNext
  ?.let { next ->
    if (next.elementType == TokenType.WHITE_SPACE && '\n' !in next.text) {
      next.treeNext
    } else {
      next
    }
  }
  ?.takeIf { it.elementType == KtTokens.EOL_COMMENT }

private fun ASTNode.childNodes() = generateSequence(firstChildNode, ASTNode::getTreeNext)

/** Trailing commas follow `FormatConfig.trailingCommas` and never change meaning. */
private fun ASTNode.isTrailingComma(): Boolean {
  if (elementType != KtTokens.COMMA) return false
  val next = generateSequence(treeNext, ASTNode::getTreeNext)
    .firstOrNull {
      it.elementType != TokenType.WHITE_SPACE &&
          it.elementType !in KtTokens.COMMENTS
    }
  return next == null ||
      next.elementType in listClosers ||
      next.elementType == KtTokens.SEMICOLON
}

private val parentheses = setOf(KtTokens.LPAR, KtTokens.RPAR)

private val braces = setOf(KtTokens.LBRACE, KtTokens.RBRACE)

private val listClosers = setOf(
  KtTokens.RPAR,
  KtTokens.GT,
  KtTokens.RBRACKET,
  KtTokens.ARROW
)
