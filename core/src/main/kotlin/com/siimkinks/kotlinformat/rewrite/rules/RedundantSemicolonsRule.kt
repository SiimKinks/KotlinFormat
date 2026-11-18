package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.wordSeparator
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.impl.source.tree.TreeUtil
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtLabeledExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtLoopExpression
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtWhenEntry

/**
 * Removes semicolons that only end a statement, declaration or `when` entry. A semicolon followed by more code on the
 * same line becomes a line break. The one ending an enum's entries is kept when members follow it, as are ones before a
 * token that could otherwise continue the previous statement or entry.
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
    val text = file.text
    val semicolons = mutableListOf<ASTNode>()
    visit(file.node) {
      if (isRemovable(it)) semicolons += it
    }
    val removable = semicolons
      .map(ASTNode::getStartOffset)
      .toSet()
    return semicolons.mapNotNull { semicolon ->
      val offset = semicolon.startOffset
      val line = text.lineAround(offset)
      val lineSemicolons = line.filter { text[it] == ';' }
      val alone = line.all { text[it] in " \t;" } &&
          lineSemicolons.all(removable::contains)
      when {
        !alone -> TextEdit(
          start = offset,
          end = offset + 1,
          replacement = when {
            semicolon.treeParent.elementType == KtNodeTypes.THEN -> wordSeparator(
              text = text,
              index = offset + 1
            )
            endsLine(semicolon) ||
                (line.first until offset).all { text[it] in " \t" } -> ""
            else -> "\n"
          }
        )
        offset == lineSemicolons.first() -> TextEdit(
          start = line.first,
          end = minOf(line.last + 2, text.length),
          replacement = ""
        )
        else -> null
      }
    }
  }

  private fun isRemovable(semicolon: ASTNode): Boolean {
    val parent = semicolon.treeParent
    if (semicolon.endsEmptyBody()) return false
    val next = generateSequence(
      TreeUtil.nextLeaf(semicolon),
      TreeUtil::nextLeaf
    )
    .firstOrNull(ASTNode::isCode)
    return when {
      parent.isEnumBody() && semicolon.endsEnumEntries() -> next?.closes(parent) == true
      parent.elementType == KtNodeTypes.THEN -> true
      parent.elementType == KtNodeTypes.PROPERTY_ACCESSOR -> next?.startsAccessorOf(parent.treeParent) == true
      parent.elementType == KtNodeTypes.ENUM_ENTRY -> next?.closes(parent.treeParent) == true
      parent.elementType == KtNodeTypes.WHEN -> next?.startsLambda() != true
      parent.elementType in removableParents || parent.psi is KtFile -> next?.elementType !in continuingTokens &&
          next?.startsLambda() != true
      else -> false
    }
  }

  private fun ASTNode.isEnumBody() = (treeParent?.psi as? KtClass)?.isEnum() == true

  private fun ASTNode.endsEnumEntries(): Boolean =
      treeParent.findChildByType(KtNodeTypes.ENUM_ENTRY) == null &&
      generateSequence(treePrev, ASTNode::getTreePrev)
        .none { it.psi is KtDeclaration || it.elementType == KtTokens.SEMICOLON }

  private fun ASTNode.startsLambda() = generateSequence(
    psi,
    PsiElement::getParent
  )
  .takeWhile { it.textRange.startOffset == startOffset && it !is KtWhenEntry }
  .any(PsiElement::isLambda)

  private fun ASTNode.closes(body: ASTNode) = elementType == KtTokens.RBRACE && treeParent == body

  private fun ASTNode.startsAccessorOf(
    property: ASTNode
  ): Boolean {
    val accessor = PsiTreeUtil
      .getParentOfType(psi, KtPropertyAccessor::class.java)
      ?: return false
    return accessor.node.treeParent == property &&
        accessor.textRange.startOffset == startOffset
  }

  private fun ASTNode.endsEmptyBody(): Boolean {
    val previous = generateSequence(
      TreeUtil.prevLeaf(this),
      TreeUtil::prevLeaf
    )
    .firstOrNull(ASTNode::isCode)
    ?: return false
    return when (val owner = previous.treeParent.psi) {
      is KtLoopExpression -> previous.elementType == KtTokens.RPAR && owner.body == null
      is KtIfExpression -> when (previous.elementType) {
        KtTokens.RPAR -> owner.then == null
        KtTokens.ELSE_KEYWORD -> owner.`else` == null
        else -> false
      }
      else -> false
    }
  }

  private fun endsLine(semicolon: ASTNode): Boolean {
    val next = generateSequence(
      TreeUtil.nextLeaf(semicolon),
      TreeUtil::nextLeaf
    )
    .firstOrNull {
      it.elementType != KtTokens.BLOCK_COMMENT &&
          (it.elementType != TokenType.WHITE_SPACE || '\n' in it.text)
    }
    return next == null ||
        next.elementType == TokenType.WHITE_SPACE ||
        next.elementType == KtTokens.EOL_COMMENT ||
        next.elementType == KtTokens.RBRACE
  }

  private fun visit(
    node: ASTNode,
    onSemicolon: (ASTNode) -> Unit
  ) {
    if (node.elementType == KtTokens.SEMICOLON) onSemicolon(node)
    var child = node.firstChildNode
    while (child != null) {
      visit(child, onSemicolon)
      child = child.treeNext
    }
  }
}

private fun PsiElement.isLambda(): Boolean = when (this) {
  is KtLambdaExpression -> true
  is KtLabeledExpression -> baseExpression?.isLambda() == true
  is KtAnnotatedExpression -> baseExpression?.isLambda() == true
  else -> false
}

private fun ASTNode.isCode() =
    elementType != TokenType.WHITE_SPACE &&
    PsiTreeUtil.getParentOfType(psi, PsiComment::class.java, false) == null

private fun String.lineAround(offset: Int): IntRange {
  val start = lastIndexOf('\n', startIndex = offset - 1) + 1
  val end = indexOf('\n', startIndex = offset)
    .takeIf { it >= 0 }
    ?: length
  return start until end
}
