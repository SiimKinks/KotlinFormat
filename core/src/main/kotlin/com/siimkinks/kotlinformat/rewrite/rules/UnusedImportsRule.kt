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
    if (imports.isEmpty() || importList.node.comments().isNotEmpty()) return emptyList()
    val used = usedNames(file.node)
    val unused = imports.map { !it.isUsed(used) }
    return unused.indices
      .filter { unused[it] && (it == 0 || !unused[it - 1]) }
      .map { first ->
        val last = (first..imports.lastIndex)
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

  private fun KtImportDirective.isUsed(used: Set<String>): Boolean {
    val reference = importedReference
    val segment = when (reference) {
      is KtDotQualifiedExpression -> reference.selectorExpression
      else -> reference
    }
    val original = (segment as? KtSimpleNameExpression)?.getReferencedName()
    if (isAllUnder || original == null) return true
    val alias = alias?.nameIdentifier?.text?.let(KtPsiUtil::unquoteIdentifier)
    return listOfNotNull(original, alias)
      .any { it in used || it in implicitNames || OperatorNameConventions.COMPONENT_REGEX.matches(it) }
  }

  private fun usedNames(root: ASTNode): Set<String> {
    val names = HashSet<String>()
    fun visit(node: ASTNode, header: Boolean) {
      when {
        node.psi is KDoc -> names += (word.findAll(node.text) + backticked.findAll(node.text))
          .map { it.groupValues.last() }
        node.psi is PsiComment -> Unit
        node.elementType == KtTokens.IDENTIFIER -> if (!header) names += KtPsiUtil.unquoteIdentifier(node.text)
        else -> {
          val inHeader = header || node.psi is KtImportList || node.psi is KtPackageDirective
          var child = node.firstChildNode
          while (child != null) {
            visit(
              node = child,
              header = inHeader
            )
            child = child.treeNext
          }
        }
      }
    }
    visit(
      node = root,
      header = false
    )
    return names
  }
}
