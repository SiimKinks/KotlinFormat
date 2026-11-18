package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.parse.comments
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.kdoc.psi.api.KDoc
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtImportList
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtSimpleNameExpression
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
        .node
        .comments()
        .isNotEmpty()
    ) {
      return emptyList()
    }
    val names = imports.map { it.namesToFind() }
    val candidates = names.flatMapTo(HashSet()) { it.orEmpty() }
    if (candidates.isEmpty()) return emptyList()
    val kdocs = mutableListOf<ASTNode>()
    val used = usedNames(
      root = file.node,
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
    val original = (segment as? KtSimpleNameExpression)?.getReferencedName()
    if (isAllUnder || original == null) return null
    val alias = alias
      ?.nameIdentifier
      ?.text
      ?.let(KtPsiUtil::unquoteIdentifier)
    return listOfNotNull(original, alias).takeUnless { names ->
      names.any {
        it in implicitNames ||
            OperatorNameConventions.COMPONENT_REGEX.matches(it)
      }
    }
  }

  private fun usedNames(
    root: ASTNode,
    candidates: Set<String>,
    kdocs: MutableList<ASTNode>
  ): MutableSet<String> {
    val used = HashSet<String>()
    val lengths = BooleanArray(candidates.maxOf(String::length) + 1)
    for (candidate in candidates) {
      lengths[candidate.length] = true
    }
    fun visit(node: ASTNode, header: Boolean): Boolean {
      when {
        node.psi is KDoc -> kdocs += node
        node.psi is PsiComment -> Unit
        node.elementType == KtTokens.IDENTIFIER -> {
          val length = node.textLength
          if (
            header ||
            !(lengths.getOrElse(length) { false } || lengths.getOrElse(length - 2) { false })
          ) {
            return false
          }
          val name = KtPsiUtil.unquoteIdentifier(node.text)
          if (name in candidates) used += name
          return used.size == candidates.size
        }
        else -> {
          val inHeader = header ||
              node.psi is KtImportList ||
              node.psi is KtPackageDirective
          var child = node.firstChildNode
          while (child != null) {
            val done = visit(
              node = child,
              header = inHeader
            )
            if (done) return true
            child = child.treeNext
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
