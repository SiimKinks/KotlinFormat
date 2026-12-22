package com.siimkinks.kotlinformat.syntax

import org.jetbrains.kotlin.com.intellij.openapi.util.TextRange
import org.jetbrains.kotlin.com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.com.intellij.psi.tree.TokenSet

/** What the next node is created from. The tree builder reuses one seed for a whole file. */
internal class NodeSeed(val source: String) {
  lateinit var type: IElementType

  var start = 0
}

/**
 * A node of the syntax tree: a token, a comment, whitespace or a [KtElement] with children. Trees never change once
 * they are built.
 */
internal open class SyntaxNode(seed: NodeSeed) {
  private val source = seed.source

  val elementType: IElementType = seed.type

  val startOffset: Int = seed.start

  var endOffset: Int = seed.start
    private set

  var parent: SyntaxNode? = null
    private set

  var prevSibling: SyntaxNode? = null
    private set

  var nextSibling: SyntaxNode? = null
    private set

  var firstChild: SyntaxNode? = null
    private set

  var lastChild: SyntaxNode? = null
    private set

  val textLength: Int get() = endOffset - startOffset

  val textRange: TextRange get() = TextRange(startOffset, endOffset)

  val text: String get() = source.substring(startOffset, endOffset)

  fun textContains(char: Char): Boolean = (startOffset until endOffset).any { source[it] == char }

  fun append(child: SyntaxNode) {
    child.parent = this
    when (val last = lastChild) {
      null -> firstChild = child
      else -> {
        last.nextSibling = child
        child.prevSibling = last
      }
    }
    lastChild = child
  }

  fun finish(end: Int) {
    endOffset = end
  }

  fun findChildByType(type: IElementType): SyntaxNode? = firstChild { it.elementType === type }

  fun findChildByType(types: TokenSet): SyntaxNode? = firstChild { it.elementType in types }

  override fun toString(): String = elementType.toString()
}

internal class WhiteSpace(seed: NodeSeed) : SyntaxNode(seed)

internal open class Comment(seed: NodeSeed) : SyntaxNode(seed)

internal class KDoc(seed: NodeSeed) : Comment(seed)

internal inline fun SyntaxNode.forEachChild(
  action: (SyntaxNode) -> Unit
) {
  var child = firstChild
  while (child != null) {
    action(child)
    child = child.nextSibling
  }
}

internal inline fun SyntaxNode.firstChild(
  predicate: (SyntaxNode) -> Boolean
): SyntaxNode? {
  forEachChild {
    if (predicate(it)) return it
  }
  return null
}

internal inline fun <reified T : SyntaxNode> SyntaxNode.child(): T? {
  forEachChild {
    if (it is T) return it
  }
  return null
}

internal inline fun <reified T : SyntaxNode> SyntaxNode.childrenOfType(): List<T> {
  var result: ArrayList<T>? = null
  forEachChild {
    if (it is T) {
      val list = result
        ?: ArrayList<T>().also { created ->
          result = created
        }
      list += it
    }
  }
  return result ?: emptyList()
}

internal inline fun <reified T : SyntaxNode> SyntaxNode.nextSiblingOfType(): T? {
  var sibling = nextSibling
  while (sibling != null) {
    if (sibling is T) return sibling
    sibling = sibling.nextSibling
  }
  return null
}

internal inline fun <reified T : SyntaxNode> SyntaxNode.prevSiblingOfType(): T? {
  var sibling = prevSibling
  while (sibling != null) {
    if (sibling is T) return sibling
    sibling = sibling.prevSibling
  }
  return null
}

internal inline fun <reified T : SyntaxNode> SyntaxNode.parentOfType(): T? {
  var ancestor = parent
  while (ancestor != null) {
    if (ancestor is T) return ancestor
    ancestor = ancestor.parent
  }
  return null
}

internal fun SyntaxNode.children(): Sequence<SyntaxNode> = generateSequence(firstChild, SyntaxNode::nextSibling)

internal fun SyntaxNode.nextSiblings(): Sequence<SyntaxNode> = generateSequence(nextSibling, SyntaxNode::nextSibling)

internal fun SyntaxNode.prevSiblings(): Sequence<SyntaxNode> = generateSequence(prevSibling, SyntaxNode::prevSibling)

/** The token after this node, skipping nodes without text. */
internal fun SyntaxNode.nextLeaf(): SyntaxNode? {
  var node = this
  while (true) {
    var sibling = node.nextSibling
    while (sibling != null) {
      sibling
        .firstLeaf()
        ?.let {
          return it
        }
      sibling = sibling.nextSibling
    }
    node = node.parent ?: return null
  }
}

/** The token before this node, skipping nodes without text. */
internal fun SyntaxNode.prevLeaf(): SyntaxNode? {
  var node = this
  while (true) {
    var sibling = node.prevSibling
    while (sibling != null) {
      sibling
        .lastLeaf()
        ?.let {
          return it
        }
      sibling = sibling.prevSibling
    }
    node = node.parent ?: return null
  }
}

internal fun SyntaxNode.firstLeaf(): SyntaxNode? {
  if (this !is KtElement) return this
  forEachChild { child ->
    child
      .firstLeaf()
      ?.let {
        return it
      }
  }
  return null
}

internal fun SyntaxNode.lastLeaf(): SyntaxNode? {
  if (this !is KtElement) return this
  var child = lastChild
  while (child != null) {
    child
      .lastLeaf()
      ?.let {
        return it
      }
    child = child.prevSibling
  }
  return null
}

internal inline fun SyntaxNode.forEachInPreOrder(
  action: (SyntaxNode) -> Unit
) {
  var node = this
  while (true) {
    action(node)
    node = node
      .firstChild
      ?: run {
        var current = node
        while (current !== this) {
          current.nextSibling?.let {
            return@run it
          }
          current = checkNotNull(current.parent)
        }
        return
      }
  }
}

internal inline fun <reified T : SyntaxNode> SyntaxNode.descendantsOfType(): List<T> {
  val result = ArrayList<T>()
  forEachInPreOrder {
    if (it is T) result += it
  }
  return result
}

internal fun unquoteIdentifier(quoted: String): String = when {
  quoted.length >= 2 &&
      quoted.startsWith('`') &&
      quoted.endsWith('`') -> quoted.substring(1, quoted.length - 1)
  else -> quoted
}

internal fun KtExpression.unwrapped(): KtExpression = when (this) {
  is KtLabeledExpression -> baseExpression
    ?.unwrapped()
    ?: this
  is KtAnnotatedExpression -> baseExpression
    ?.unwrapped()
    ?: this
  else -> this
}
