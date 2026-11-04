package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.psi.KtFile

/** Sorts imports lexicographically and removes duplicates. Leaves import lists containing comments alone. */
internal object SortImportsRule : Rule {
  override val id = "sortImports"

  override fun edits(file: KtFile): List<TextEdit> {
    val importList = file.importList ?: return emptyList()
    val imports = importList.imports
    if (imports.isEmpty() || importList.node.comments().isNotEmpty()) {
      return emptyList()
    }
    val current = imports.map { it.text.collapseWhitespace() }
    val sorted = current
      .distinct()
      .sorted()
    if (sorted == current) return emptyList()
    return listOf(
      TextEdit(
        start = importList.textRange.startOffset,
        end = importList.textRange.endOffset,
        replacement = sorted.joinToString("\n")
      )
    )
  }
}
