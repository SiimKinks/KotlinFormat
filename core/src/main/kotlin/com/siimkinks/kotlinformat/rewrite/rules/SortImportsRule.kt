package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.parse.compactText
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportDirective

/**
 * Sorts imports in IntelliJ's default Kotlin layout and removes duplicates: all other imports, then `java`, `javax` and
 * `kotlin` imports, then alias imports, each group sorted lexicographically. Leaves import lists containing comments
 * alone.
 */
internal object SortImportsRule : Rule {
  override val id = "sortImports"

  private val platformPackages = listOf("java.", "javax.", "kotlin.")

  override fun edits(file: KtFile): List<TextEdit> {
    val importList = file.importList ?: return emptyList()
    val imports = importList.imports
    if (
      imports.isEmpty() ||
      importList
        .node
        .comments()
        .isNotEmpty()
    ) {
      return emptyList()
    }
    val current = imports.map { it.node.compactText() }
    val sorted = imports
      .associateBy { it.node.compactText() }
      .entries
      .sortedWith(
        compareBy(
          { group(it.value) },
          { it.key }
        )
      )
      .map { it.key }
    if (sorted == current) return emptyList()
    return listOf(
      TextEdit(
        start = importList.textRange.startOffset,
        end = importList.textRange.endOffset,
        replacement = sorted.joinToString("\n")
      )
    )
  }

  private fun group(import: KtImportDirective): Int {
    if (import.aliasName != null) return platformPackages.size + 1
    val path = "${import.importedFqName?.asString()}."
    return platformPackages.indexOfFirst(path::startsWith) + 1
  }
}
