package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import com.siimkinks.kotlinformat.rewrite.wordSeparator
import com.siimkinks.kotlinformat.syntax.Comment
import com.siimkinks.kotlinformat.syntax.KtAnnotatedExpression
import com.siimkinks.kotlinformat.syntax.KtClass
import com.siimkinks.kotlinformat.syntax.KtDeclaration
import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtLabeledExpression
import com.siimkinks.kotlinformat.syntax.KtLambdaExpression
import com.siimkinks.kotlinformat.syntax.KtLoopExpression
import com.siimkinks.kotlinformat.syntax.KtPropertyAccessor
import com.siimkinks.kotlinformat.syntax.KtWhenEntry
import com.siimkinks.kotlinformat.syntax.SyntaxNode
import com.siimkinks.kotlinformat.syntax.child
import com.siimkinks.kotlinformat.syntax.nextLeaf
import com.siimkinks.kotlinformat.syntax.parentOfType
import com.siimkinks.kotlinformat.syntax.prevLeaf
import com.siimkinks.kotlinformat.syntax.prevSiblings
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.lexer.KtTokens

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
    val semicolons = mutableListOf<SyntaxNode>()
    visit(file) {
      if (isRemovable(it)) semicolons += it
    }
    val removable = semicolons
      .map(SyntaxNode::startOffset)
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
            semicolon.parent?.elementType == KtNodeTypes.THEN -> wordSeparator(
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

  private fun isRemovable(semicolon: SyntaxNode): Boolean {
    val parent = checkNotNull(semicolon.parent)
    if (semicolon.endsEmptyBody()) return false
    val next = generateSequence(
      semicolon.nextLeaf(),
      SyntaxNode::nextLeaf
    )
    .firstOrNull(SyntaxNode::isCode)
    return when {
      parent.isEnumBody() && semicolon.endsEnumEntries() -> next?.closes(parent) == true
      parent.elementType == KtNodeTypes.THEN -> true
      parent.elementType == KtNodeTypes.PROPERTY_ACCESSOR -> next?.startsAccessorOf(checkNotNull(parent.parent)) == true
      parent.elementType == KtNodeTypes.ENUM_ENTRY -> next?.closes(checkNotNull(parent.parent)) == true
      parent.elementType == KtNodeTypes.WHEN -> next?.startsLambda() != true
      parent.elementType in removableParents || parent is KtFile -> next?.elementType !in continuingTokens &&
          next?.startsLambda() != true
      else -> false
    }
  }

  private fun SyntaxNode.isEnumBody() = (parent as? KtClass)?.isEnum == true

  private fun SyntaxNode.endsEnumEntries(): Boolean =
      parent?.findChildByType(KtNodeTypes.ENUM_ENTRY) == null &&
      prevSiblings()
        .none { it is KtDeclaration || it.elementType == KtTokens.SEMICOLON }

  private fun SyntaxNode.startsLambda() = generateSequence(
    this,
    SyntaxNode::parent
  )
  .takeWhile { it.textRange.startOffset == startOffset && it !is KtWhenEntry }
  .any(SyntaxNode::isLambda)

  private fun SyntaxNode.closes(body: SyntaxNode) = elementType == KtTokens.RBRACE && parent == body

  private fun SyntaxNode.startsAccessorOf(
    property: SyntaxNode
  ): Boolean {
    val accessor = parentOfType<KtPropertyAccessor>() ?: return false
    return accessor.parent == property &&
        accessor.textRange.startOffset == startOffset
  }

  private fun SyntaxNode.endsEmptyBody(): Boolean {
    val previous = generateSequence(prevLeaf(), SyntaxNode::prevLeaf)
      .firstOrNull(SyntaxNode::isCode)
      ?: return false
    return when (val owner = previous.parent) {
      is KtLoopExpression -> previous.elementType == KtTokens.RPAR && owner.body == null
      is KtIfExpression -> when (previous.elementType) {
        KtTokens.RPAR -> owner.then == null
        KtTokens.ELSE_KEYWORD -> owner.`else` == null
        else -> false
      }
      else -> false
    }
  }

  private fun endsLine(semicolon: SyntaxNode): Boolean {
    val next = generateSequence(
      semicolon.nextLeaf(),
      SyntaxNode::nextLeaf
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
    node: SyntaxNode,
    onSemicolon: (SyntaxNode) -> Unit
  ) {
    if (node.elementType == KtTokens.SEMICOLON) onSemicolon(node)
    var child = node.firstChild
    while (child != null) {
      visit(child, onSemicolon)
      child = child.nextSibling
    }
  }
}

private fun SyntaxNode.isLambda(): Boolean = when (this) {
  is KtLambdaExpression -> true
  is KtLabeledExpression -> baseExpression?.isLambda() == true
  is KtAnnotatedExpression -> baseExpression?.isLambda() == true
  else -> false
}

private fun SyntaxNode.isCode() = elementType != TokenType.WHITE_SPACE && this !is Comment

private fun String.lineAround(offset: Int): IntRange {
  val start = lastIndexOf('\n', startIndex = offset - 1) + 1
  val end = indexOf('\n', startIndex = offset)
    .takeIf { it >= 0 }
    ?: length
  return start until end
}
