package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportDirective

/** Sorts imports lexicographically and removes exact duplicates. Leaves import lists containing comments alone. */
internal object SortImportsRule : Rule {
  override val id = "sortImports"

  override fun edits(file: KtFile): List<TextEdit> {
    val importList = file.importList ?: return emptyList()
    val imports = importList.imports
    if (imports.isEmpty() || PsiTreeUtil.findChildOfType(importList, PsiComment::class.java) != null) {
      return emptyList()
    }
    val sorted = imports
      .map(KtImportDirective::getText)
      .distinct()
      .sorted()
    if (sorted == imports.map(KtImportDirective::getText)) return emptyList()
    return listOf(
      TextEdit(
        start = importList.textRange.startOffset,
        end = importList.textRange.endOffset,
        replacement = sorted.joinToString("\n")
      )
    )
  }
}
