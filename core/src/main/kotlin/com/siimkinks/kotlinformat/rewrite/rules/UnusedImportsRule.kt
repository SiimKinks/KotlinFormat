package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KDoc
import com.siimkinks.kotlinformat.syntax.KtDotQualifiedExpression
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtImportDirective
import com.siimkinks.kotlinformat.syntax.KtImportList
import com.siimkinks.kotlinformat.syntax.KtPackageDirective
import com.siimkinks.kotlinformat.syntax.KtSimpleNameExpression
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.unquoteIdentifier
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.types.expressions.OperatorConventions
import org.jetbrains.kotlin.util.OperatorNameConventions

internal object UnusedImportsRule : Rule {
  override val id = "unusedImports"

  private val implicitNames = (OperatorConventions.CONVENTION_NAMES + OperatorConventions.ASSIGN_METHOD)
    .map(Name::asString)
    .toSet()

  private val word = Regex("[\\p{L}\\p{N}_]+")
  private val backticked = Regex("`([^`\n]+)`")

  override fun edits(file: KtFile): List<TextEdit> {
    val importList = file.importList ?: return emptyList()
    val imports = importList.imports
    if (
      imports.isEmpty() ||
      importList
        .comments()
        .isNotEmpty()
    ) {
      return emptyList()
    }
    val names = imports.map { it.namesToFind() }
    val candidates = names.flatMapTo(HashSet()) { it.orEmpty() }
    if (candidates.isEmpty()) return emptyList()
    val kdocs = mutableListOf<SyntaxNode>()
    val used = usedNames(
      root = file,
      candidates = candidates,
      kdocs = kdocs
    )
    var unused = names.map { it != null && it.none(used::contains) }
    if (true in unused && kdocs.isNotEmpty()) {
      for (kdoc in kdocs) {
        (word.findAll(kdoc.text) + backticked.findAll(kdoc.text)).mapTo(used) { it.groupValues.last() }
      }
      unused = names.map { it != null && it.none(used::contains) }
    }
    return unused
      .indices
      .filter { unused[it] && (it == 0 || !unused[it - 1]) }
      .map { first ->
        val last = (first .. imports.lastIndex)
          .takeWhile(unused::get)
          .last()
        TextEdit(
          start = when {
            last == imports.lastIndex && first > 0 -> imports[first - 1].textRange.endOffset
            else -> imports[first].textRange.startOffset
          },
          end = when (last) {
            imports.lastIndex -> imports[last].textRange.endOffset
            else -> imports[last + 1].textRange.startOffset
          },
          replacement = ""
        )
      }
  }

  private fun KtImportDirective.namesToFind(): List<String>? {
    val segment = when (val reference = importedReference) {
      is KtDotQualifiedExpression -> reference.selectorExpression
      else -> reference
    }
    val original = (segment as? KtSimpleNameExpression)?.referencedName
    if (isAllUnder || original == null) return null
    val alias = alias
      ?.nameIdentifier
      ?.text
      ?.let(::unquoteIdentifier)
    return listOfNotNull(original, alias).takeUnless { names ->
      names.any {
        it in implicitNames ||
            OperatorNameConventions.COMPONENT_REGEX.matches(it)
      }
    }
  }

  private fun usedNames(
    root: SyntaxNode,
    candidates: Set<String>,
    kdocs: MutableList<SyntaxNode>
  ): MutableSet<String> {
    val used = HashSet<String>()
    val lengths = BooleanArray(candidates.maxOf(String::length) + 1)
    for (candidate in candidates) {
      lengths[candidate.length] = true
    }
    fun visit(node: SyntaxNode, header: Boolean): Boolean {
      when {
        node is KDoc -> kdocs += node
        node is Comment -> Unit
        node.elementType == KtTokens.IDENTIFIER -> {
          val length = node.textLength
          if (
            header ||
            !(lengths.getOrElse(length) { false } || lengths.getOrElse(length - 2) { false })
          ) {
            return false
          }
          val name = unquoteIdentifier(node.text)
          if (name in candidates) used += name
          return used.size == candidates.size
        }
        else -> {
          val inHeader = header || node is KtImportList || node is KtPackageDirective
          var child = node.firstChild
          while (child != null) {
            val done = visit(
              node = child,
              header = inHeader
            )
            if (done) return true
            child = child.nextSibling
          }
        }
      }
      return false
    }
    visit(
      node = root,
      header = false
    )
    return used
  }
}
