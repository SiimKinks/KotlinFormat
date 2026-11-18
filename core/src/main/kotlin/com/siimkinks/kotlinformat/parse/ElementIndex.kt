package com.siimkinks.kotlinformat.parse

import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.openapi.util.Key
import org.jetbrains.kotlin.com.intellij.psi.PsiErrorElement
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtFile

internal inline fun <reified T : KtElement> KtFile.elementsOfType(): List<T> = elementsOfType(T::class.java)

internal fun <T : KtElement> KtFile.elementsOfType(
  type: Class<T>
): List<T> {
  val index = getUserData(indexKey)
    ?: ElementIndex(node).also {
      putUserData(indexKey, it)
    }
  return index.ofType(type)
}

internal fun KtFile.firstError(): PsiErrorElement? {
  node.forEachInPreOrder {
    if (it is PsiErrorElement) return it
  }
  return null
}

internal fun KtFile.indexOrFirstError(): PsiErrorElement? {
  val index = ElementIndex()
  node.forEachInPreOrder { node ->
    if (node is PsiErrorElement) return node
    index.add(node)
  }
  putUserData(indexKey, index)
  return null
}

private val indexKey = Key.create<ElementIndex>("kotlinformat.elementIndex")

private class ElementIndex() {
  private val elements = ArrayList<KtElement>()
  private val byClass = HashMap<Class<*>, MutableList<KtElement>>()
  private val byType = HashMap<Class<*>, List<KtElement>>()

  constructor(root: ASTNode) : this() {
    root.forEachInPreOrder(::add)
  }

  fun add(node: ASTNode) {
    val element = node.psi as? KtElement ?: return
    elements += element
    byClass.getOrPut(element.javaClass, ::ArrayList) += element
  }

  @Suppress("UNCHECKED_CAST")
  fun <T : KtElement> ofType(type: Class<T>): List<T> = byType.getOrPut(type) {
    val classes = byClass.keys.filter(type::isAssignableFrom)
    when (classes.size) {
      0 -> emptyList()
      1 -> byClass.getValue(classes.single())
      else -> elements.filter(type::isInstance)
    }
  } as List<T>
}
