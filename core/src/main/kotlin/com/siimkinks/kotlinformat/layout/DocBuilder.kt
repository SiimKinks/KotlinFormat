package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.FormatConfig
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtImportList
import org.jetbrains.kotlin.psi.KtPackageDirective

/**
 * Converts a syntax tree into a [Doc], ignoring the original whitespace except blank lines (capped at one) and
 * comments.
 *
 * Skeleton: only file-level structure is laid out. Declarations are still emitted verbatim until their layout is
 * implemented node by node.
 */
internal class DocBuilder(private val config: FormatConfig) {
  fun build(file: KtFile): Doc {
    val parts = mutableListOf<Doc>()
    var previous: PsiElement? = null
    var whitespace: String? = null
    for (child in generateSequence(file.firstChild, PsiElement::getNextSibling)) {
      when {
        child is PsiWhiteSpace -> whitespace = child.text
        child.textLength == 0 -> Unit
        else -> {
          if (previous != null) {
            parts += separator(
              previous = previous,
              whitespace = whitespace
            )
          }
          parts += element(child)
          previous = child
          whitespace = null
        }
      }
    }
    if (parts.isNotEmpty()) parts += Doc.HardLine
    return Doc.Concat(parts)
  }

  private fun separator(previous: PsiElement, whitespace: String?): Doc {
    val newlines = whitespace?.count { it == '\n' } ?: 0
    return when {
      previous is KtPackageDirective || previous is KtImportList || newlines >= 2 -> blankLine
      newlines == 1 -> Doc.HardLine
      whitespace != null -> text(" ")
      else -> Doc.Concat(emptyList())
    }
  }

  private fun element(element: PsiElement): Doc = when {
    element is KtImportList && PsiTreeUtil.findChildOfType(element, PsiComment::class.java) == null -> imports(element)
    else -> Doc.Verbatim(element.text)
  }

  private fun imports(importList: KtImportList): Doc = Doc.Concat(
    importList.imports
      .map(KtImportDirective::getText)
      .flatMap { listOf(Doc.HardLine, Doc.Verbatim(it)) }
      .drop(1)
  )
}
