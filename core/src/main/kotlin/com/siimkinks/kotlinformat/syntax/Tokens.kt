package com.siimkinks.kotlinformat.syntax

import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.lexer.KotlinLexer
import org.jetbrains.kotlin.lexer.KtTokens

/** The tokens of a source text, whitespace and comments included. */
internal class Tokens(source: String) {
  private var types = arrayOfNulls<IElementType>(source.length / 3 + 16)
  private var starts = IntArray(types.size + 1)

  /** For each token, the first token from it on that is neither whitespace nor a comment. */
  private val significant: IntArray

  private val afterNewline: BooleanArray

  var size = 0
    private set

  init {
    val lexer = KotlinLexer()
    lexer.start(source)
    while (true) {
      val type = lexer.tokenType ?: break
      if (size == types.size) {
        types = types.copyOf(size * 2)
        starts = starts.copyOf(size * 2 + 1)
      }
      types[size] = type
      starts[size] = lexer.tokenStart
      size++
      lexer.advance()
    }
    starts[size] = source.length
    significant = IntArray(size + 1)
    significant[size] = size
    for (token in size - 1 downTo 0) {
      significant[token] = when {
        isTrivia(type(token)) -> significant[token + 1]
        else -> token
      }
    }
    afterNewline = BooleanArray(size)
    var newline = false
    for (token in 0 until size) {
      afterNewline[token] = newline
      if (significant[token] == token) {
        newline = false
      } else if (!newline && type(token) == TokenType.WHITE_SPACE) {
        var offset = starts[token]
        while (offset < starts[token + 1] && !newline) {
          newline = source[offset++] == '\n'
        }
      }
    }
  }

  fun type(token: Int): IElementType = checkNotNull(types[token])

  fun typeOrNull(token: Int): IElementType? = when (token) {
    in 0 until size -> types[token]
    else -> null
  }

  /** Where [token] starts, or the end of the source for the position after the last token. */
  fun start(token: Int): Int = starts[token]

  fun isTrivia(token: Int): Boolean = significant[token] != token

  fun significantFrom(token: Int): Int = when {
    token < size -> significant[token]
    else -> size
  }

  /** Whether a line break separates [token] from the token before it, whitespace and comments aside. */
  fun isAfterNewline(token: Int): Boolean = afterNewline[token]

  fun remap(token: Int, type: IElementType) {
    types[token] = type
  }

  fun types(from: Int, to: Int): List<IElementType> = object : AbstractList<IElementType>() {
    override val size = to - from

    override fun get(index: Int) = type(from + index)
  }
}

internal fun isTrivia(type: IElementType): Boolean =
    type === TokenType.WHITE_SPACE ||
    type === KtTokens.EOL_COMMENT ||
    type === KtTokens.BLOCK_COMMENT ||
    type === KtTokens.DOC_COMMENT ||
    type === KtTokens.SHEBANG_COMMENT
