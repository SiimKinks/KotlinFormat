package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.TreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLoopExpression

/**
 * Removes semicolons that only end a statement or declaration. A semicolon followed by more code on the same line
 * becomes a line break. Semicolons in enums and `when` are kept, as are ones before a token that could otherwise
 * continue the previous statement.
 */
internal object RedundantSemicolonsRule : Rule {
  override val id = "redundantSemicolons"

  private val removableParents = setOf(
    KtNodeTypes.BLOCK,
    KtNodeTypes.CLASS_BODY,
    KtNodeTypes.PROPERTY,
    KtNodeTypes.FUN,
    KtNodeTypes.TYPEALIAS,
    KtNodeTypes.PACKAGE_DIRECTIVE,
    KtNodeTypes.IMPORT_DIRECTIVE
  )

  private val continuingTokens = setOf(
    KtTokens.LBRACE,
    KtTokens.LPAR,
    KtTokens.LBRACKET,
    KtTokens.PLUSPLUS,
    KtTokens.MINUSMINUS
  )

  override fun edits(file: KtFile): List<TextEdit> {
    val edits = mutableListOf<TextEdit>()
    visit(file.node) { semicolon ->
      if (isRemovable(semicolon)) {
        edits += TextEdit(
          start = semicolon.startOffset,
          end = semicolon.startOffset + 1,
          replacement = when {
            endsLine(semicolon) -> ""
            else -> "\n"
          }
        )
      }
    }
    return edits
  }

  private fun isRemovable(semicolon: ASTNode): Boolean {
    val parent = semicolon.treeParent
    if (parent.elementType !in removableParents) return false
    if (parent.elementType == KtNodeTypes.CLASS_BODY && parent.findChildByType(KtNodeTypes.ENUM_ENTRY) != null) {
      return false
    }
    if (semicolon.endsEmptyLoop()) return false
    val next = generateSequence(TreeUtil.nextLeaf(semicolon), TreeUtil::nextLeaf)
      .firstOrNull { it.elementType != TokenType.WHITE_SPACE && it.psi !is PsiComment }
    return next?.elementType !in continuingTokens
  }

  private fun ASTNode.endsEmptyLoop(): Boolean {
    val previous = generateSequence(treePrev, ASTNode::getTreePrev)
      .firstOrNull { it.elementType != TokenType.WHITE_SPACE && it.psi !is PsiComment }
    return (previous?.psi as? KtLoopExpression)?.let { it.body == null } == true
  }

  private fun endsLine(semicolon: ASTNode): Boolean {
    val next = TreeUtil.nextLeaf(semicolon) ?: return true
    return when {
      next.elementType == TokenType.WHITE_SPACE -> '\n' in next.text || TreeUtil.nextLeaf(next).let {
        it == null || it.psi is PsiComment || it.elementType == KtTokens.RBRACE
      }
      else -> next.psi is PsiComment || next.elementType == KtTokens.RBRACE
    }
  }

  private fun visit(node: ASTNode, onSemicolon: (ASTNode) -> Unit) {
    if (node.elementType == KtTokens.SEMICOLON) onSemicolon(node)
    var child = node.firstChildNode
    while (child != null) {
      visit(child, onSemicolon)
      child = child.treeNext
    }
  }
}
