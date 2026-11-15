package com.siimkinks.kotlinformat.parse

import org.jetbrains.kotlin.com.intellij.openapi.util.Key
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtFile

internal inline fun <reified T : KtElement> KtFile.elementsOfType(): List<T> = elementsOfType(T::class.java)

internal fun <T : KtElement> KtFile.elementsOfType(type: Class<T>): List<T> {
  val index = getUserData(indexKey) ?: ElementIndex(this).also { putUserData(indexKey, it) }
  return index.ofType(type)
}

private val indexKey = Key.create<ElementIndex>("kotlinformat.elementIndex")

private class ElementIndex(root: PsiElement) {
  private val elements = ArrayList<KtElement>()
  private val positionsByClass = HashMap<Class<*>, MutableList<Int>>()
  private val byType = HashMap<Class<*>, List<KtElement>>()

  init {
    var element: PsiElement? = root
    while (element != null) {
      if (element is KtElement) {
        positionsByClass.getOrPut(element.javaClass, ::mutableListOf) += elements.size
        elements += element
      }
      element = element.firstChild ?: element.nextInPreOrder(root)
    }
  }

  @Suppress("UNCHECKED_CAST")
  fun <T : KtElement> ofType(type: Class<T>): List<T> = byType.getOrPut(type) {
    val positions = positionsByClass.filterKeys(type::isAssignableFrom).values
    when (positions.size) {
      0 -> emptyList()
      1 -> positions.single().map(elements::get)
      else -> positions
        .flatten()
        .sorted()
        .map(elements::get)
    }
  } as List<T>
}

private fun PsiElement.nextInPreOrder(root: PsiElement): PsiElement? {
  var current = this
  while (current != root) {
    current.nextSibling?.let { return it }
    current = current.parent ?: return null
  }
  return null
}
