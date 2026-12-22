package com.siimkinks.kotlinformat.check

import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.layout.kdocContent
import com.siimkinks.kotlinformat.layout.trailingComments
import com.siimkinks.kotlinformat.parse.isInfixChain
import com.siimkinks.kotlinformat.parse.rawStringTrim
import com.siimkinks.kotlinformat.syntax.KtAnnotationEntry
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.children
import com.siimkinks.kotlinformat.syntax.firstChild
import com.siimkinks.kotlinformat.syntax.nextLeaf
import com.siimkinks.kotlinformat.syntax.nextSiblings
import com.siimkinks.kotlinformat.syntax.parentOfType
import com.siimkinks.kotlinformat.syntax.prevLeaf
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.lexer.KtTokens

/**
 * Compares two parse trees with whitespace ignored. Comparing tree structure rather than tokens matters in Kotlin,
 * where a line break can split one expression into two statements (`a +\n b` vs `a\n+ b`).
 */
internal object SyntaxEquivalence {
  fun firstDifference(expected: KtFile, actual: KtFile): String? {
    val expectedNodes = flatten(expected)
    val actualNodes = flatten(actual)
    val index = expectedNodes
      .indices
      .firstOrNull { it >= actualNodes.size || expectedNodes[it] != actualNodes[it] }
      ?: when {
        actualNodes.size > expectedNodes.size -> expectedNodes.size
        else -> return null
      }
    return "node #$index: expected ${expectedNodes.getOrNull(index)} but was ${actualNodes.getOrNull(index)}"
  }

  private fun flatten(root: SyntaxNode): List<String> {
    val result = mutableListOf<String>()
    val annotationComments = mutableListOf<String>()
    val pooled = HashSet<SyntaxNode>()
    val pending = ArrayDeque<Any>()
    pending.addLast(root)
    while (pending.isNotEmpty()) {
      val node = when (val next = pending.removeLast()) {
        is String -> {
          result += next
          continue
        }
        else -> next as SyntaxNode
      }
      val type = node.elementType
      val braced = node.bracedBranchStatement()
      val infixParentheses = (node as? KtParenthesizedExpression)?.expression.isInfixChain()
      val chainComments = node.ifChainComments()
      if (chainComments.isNotEmpty()) {
        pooled += chainComments
        chainComments
          .map(SyntaxNode::commentKey)
          .sortedDescending()
          .forEach(pending::addLast)
      }
      val children = when {
        pooled.isNotEmpty() &&
            chainComments.isEmpty() &&
            node in pooled -> emptyList()
        infixParentheses -> node
          .children()
          .filterNot { it.elementType in parentheses }
          .toList()
        braced != null -> node
          .children()
          .filter(SyntaxNode::isCommentNextToAnnotation)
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
          node.children()
            .filter { it.elementType != KtNodeTypes.LITERAL_STRING_TEMPLATE_ENTRY }
            .toList() + ")"
        }
        node.firstChild == null -> {
          result += "$type:${node.text}"
          emptyList()
        }
        else -> {
          result += "$type("
          val visited = mutableListOf<Any>()
          val deferred = mutableListOf<SyntaxNode>()
          val trailing = node.trailingComments()
          for (child in node.children()) {
            when {
              child in trailing -> continue
              child.isCommentBeforeLogicalOperator() -> deferred += child
              else -> visited += child
            }
            if (child.elementType == KtNodeTypes.OPERATION_REFERENCE) {
              visited.addAll(deferred)
            }
          }
          visited += ")"
          visited.addAll(trailing)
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

private fun SyntaxNode.trimmedValue(): String {
  val text = children()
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

private fun SyntaxNode.commentKey(): String = when (elementType) {
  KtTokens.DOC_COMMENT -> "$elementType:${kdocContent(text).trim().collapseWhitespace()}"
  else -> "$elementType:${text.trim().collapseWhitespace()}"
}

/** Layout breaks after `&&` and `||`, so a comment before one moves after it. */
private fun SyntaxNode.isCommentBeforeLogicalOperator(): Boolean {
  if (
    elementType !in KtTokens.COMMENTS ||
    parent?.elementType != KtNodeTypes.BINARY_EXPRESSION
  ) {
    return false
  }
  val operator = nextSiblings()
    .firstOrNull { it.elementType == KtNodeTypes.OPERATION_REFERENCE }
    ?: return false
  return operator.firstChild?.elementType == KtTokens.ANDAND ||
      operator.firstChild?.elementType == KtTokens.OROR
}

/** Layout may move a `//` comment from the end of an annotation's line to the line above it. */
private fun SyntaxNode.isCommentNextToAnnotation(): Boolean =
    elementType == KtTokens.EOL_COMMENT &&
    sequenceOf(
      generateSequence(prevLeaf(), SyntaxNode::prevLeaf),
      generateSequence(nextLeaf(), SyntaxNode::nextLeaf)
    )
    .any { leaves ->
      val code = leaves.firstOrNull {
        it.elementType != TokenType.WHITE_SPACE &&
            it.elementType !in KtTokens.COMMENTS
      }
      code?.parentOfType<KtAnnotationEntry>() != null
    }

/** The statement of a single-statement `{ … }` `if` branch, which layout may add braces around. */
private fun SyntaxNode.bracedBranchStatement(): SyntaxNode? {
  if (elementType != KtNodeTypes.BLOCK) return null
  val container = parent?.elementType
  if (container != KtNodeTypes.THEN && container != KtNodeTypes.ELSE) {
    return null
  }
  val inner = generateSequence(firstChild, SyntaxNode::nextSibling)
    .filterNot {
      it.elementType == TokenType.WHITE_SPACE ||
          it.elementType in braces ||
          it.elementType in KtTokens.COMMENTS
    }
    .toList()
  return inner
    .singleOrNull()
    ?.takeIf { it is KtExpression }
}

/**
 * Layout moves comments within an `if … else if … else` chain when it adds braces around its branches, so the comments
 * of a chain are compared as a set at its end.
 */
private fun SyntaxNode.ifChainComments(): List<SyntaxNode> {
  if (
    elementType != KtNodeTypes.IF ||
    parent?.elementType == KtNodeTypes.ELSE
  ) {
    return emptyList()
  }
  return generateSequence(this) { node ->
    node.children()
      .firstOrNull { it.elementType == KtNodeTypes.ELSE }
      ?.children()
      ?.singleOrNull { it.elementType == KtNodeTypes.IF }
  }
  .flatMap { node ->
    node.children() +
        node.children()
          .filter {
            it.elementType == KtNodeTypes.THEN ||
                it.elementType == KtNodeTypes.ELSE
          }
          .flatMap { container ->
            container.children() +
                container
                  .children()
                  .filter {
                    it.elementType == KtNodeTypes.BLOCK &&
                        it.bracedBranchStatement() != null
                  }
                  .flatMap(SyntaxNode::children)
          }
  }
  .plus(listOfNotNull(endOfLineComment()))
  .filter {
    it.elementType in KtTokens.COMMENTS &&
        !it.isCommentNextToAnnotation()
  }
  .toList()
}

private fun SyntaxNode.endOfLineComment(): SyntaxNode? = nextSibling
  ?.let { next ->
    if (next.elementType == TokenType.WHITE_SPACE && '\n' !in next.text) {
      next.nextSibling
    } else {
      next
    }
  }
  ?.takeIf { it.elementType == KtTokens.EOL_COMMENT }

/** Trailing commas follow `FormatConfig.trailingCommas` and never change meaning. */
private fun SyntaxNode.isTrailingComma(): Boolean {
  if (elementType != KtTokens.COMMA) return false
  val next = nextSiblings()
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
