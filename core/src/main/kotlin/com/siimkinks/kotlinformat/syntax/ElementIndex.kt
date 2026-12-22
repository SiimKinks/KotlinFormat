package com.siimkinks.kotlinformat.syntax

internal class ElementIndex(root: SyntaxNode) {
  private val elements = ArrayList<KtElement>()
  private val byClass = HashMap<Class<*>, MutableList<KtElement>>()
  private val byType = HashMap<Class<*>, List<KtElement>>()

  init {
    root.forEachInPreOrder {
      if (it is KtElement) {
        elements += it
        byClass.getOrPut(it.javaClass, ::ArrayList) += it
      }
    }
  }

  @Suppress("UNCHECKED_CAST")
  fun <T : Any> ofType(type: Class<T>): List<T> = byType.getOrPut(type) {
    val classes = byClass.keys.filter(type::isAssignableFrom)
    when (classes.size) {
      0 -> emptyList()
      1 -> byClass.getValue(classes.single())
      else -> elements.filter(type::isInstance)
    }
  } as List<T>
}
