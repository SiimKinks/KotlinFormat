package com.siimkinks.kotlinformat.syntax

import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.lang.ITokenTypeRemapper
import org.jetbrains.kotlin.com.intellij.lang.LighterASTNode
import org.jetbrains.kotlin.com.intellij.lang.PsiBuilder
import org.jetbrains.kotlin.com.intellij.lang.WhitespaceSkippedCallback
import org.jetbrains.kotlin.com.intellij.lang.WhitespacesAndCommentsBinder
import org.jetbrains.kotlin.com.intellij.openapi.project.Project
import org.jetbrains.kotlin.com.intellij.openapi.util.Key
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.com.intellij.psi.tree.TokenSet
import org.jetbrains.kotlin.com.intellij.util.diff.FlyweightCapableTreeStructure
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.parsing.SemanticWhitespaceAwarePsiBuilder

/**
 * Receives the events of the Kotlin compiler's own parser and builds a [SyntaxNode] tree from them, instead of the PSI
 * that the compiler's `PsiBuilderImpl` builds. It gives the parser the same answers as `PsiBuilderImpl` wrapped in
 * `SemanticWhitespaceAwarePsiBuilderImpl`, and attaches whitespace and comments to the same nodes.
 */
internal class SyntaxTreeBuilder(
  private val source: String,
  private val tokens: Tokens
) : SemanticWhitespaceAwarePsiBuilder {
  private var current = 0
  private var atSignificantToken = false
  private var first: Marker? = null
  private var last: Edge? = null
  private var dropped: Marker? = null
  private val newlines = StateStack()
  private val joining = StateStack()

  /** The tree of everything parsed so far, or null after a syntax error. */
  fun build(isScript: Boolean): KtFile? {
    val root = checkNotNull(first)
    val seed = NodeSeed(source)
    seed.type = checkNotNull(root.type)
    val file = KtFile(
      seed = seed,
      isScript = isScript
    )
    var node: SyntaxNode = file
    var token = 0
    var bound = 0
    var edge = checkNotNull(root.next)
    while (edge !== root.end) {
      if (edge is ErrorEdge) return null
      bound = edge.bind(bound)
      token = node.appendLeaves(
        seed = seed,
        from = token,
        to = bound
      )
      seed.start = tokens.start(token)
      when (edge) {
        is Marker -> {
          val type = checkNotNull(edge.type)
          if (type == TokenType.ERROR_ELEMENT) return null
          seed.type = type
          if (edge.isCollapsed) {
            val end = checkNotNull(edge.end)
            while (edge !== end) {
              edge = checkNotNull(edge.next)
              bound = edge.bind(bound)
            }
            token = bound
            val leaf = NodeFactory.leaf(seed)
            leaf.finish(tokens.start(token))
            node.append(leaf)
          } else {
            val child = NodeFactory.element(seed)
            node.append(child)
            node = child
          }
        }
        else -> {
          node.finish(tokens.start(token))
          node = checkNotNull(node.parent)
        }
      }
      edge = checkNotNull(edge.next)
    }
    file.appendLeaves(
      seed = seed,
      from = token,
      to = tokens.size
    )
    file.finish(source.length)
    return file
  }

  private fun SyntaxNode.appendLeaves(
    seed: NodeSeed,
    from: Int,
    to: Int
  ): Int {
    for (token in from until to) {
      val start = tokens.start(token)
      val end = tokens.start(token + 1)
      if (start == end) continue
      seed.type = tokens.type(token)
      seed.start = start
      val leaf = NodeFactory.leaf(seed)
      leaf.finish(end)
      append(leaf)
    }
    return maxOf(from, to)
  }

  /** Decides which side of the edge the whitespace and comments around it go. */
  private fun Edge.bind(previous: Int): Int {
    val end = tokens.significantFrom(token)
    val binder = binder
      ?: when (this) {
        is Marker -> return maxOf(end, previous)
        else -> null
      }
    var start = maxOf(token, previous)
    while (start > previous && tokens.isTrivia(start - 1)) {
      start--
    }
    if (binder == null || start == end) return start
    return start +
        binder.getEdgePosition(
          tokens.types(start, end),
          start == 0 || end == tokens.size
        ) {
          source.subSequence(
            tokens.start(start + it),
            tokens.start(start + it + 1)
          )
        }
  }

  private fun insertLast(edge: Edge) {
    edge.previous = last
    last?.next = edge
    last = edge
  }

  private fun insertBefore(edge: Edge, next: Edge) {
    val previous = next.previous
    edge.previous = previous
    edge.next = next
    next.previous = edge
    when (previous) {
      null -> first = edge as Marker
      else -> previous.next = edge
    }
  }

  private fun remove(edge: Edge) {
    val previous = edge.previous
    val next = edge.next
    when (previous) {
      null -> first = next as Marker?
      else -> previous.next = next
    }
    when (next) {
      null -> last = previous
      else -> next.previous = previous
    }
  }

  private fun marker(token: Int): Marker {
    val reused = dropped ?: return Marker(token)
    dropped = reused.next as Marker?
    reused.reset(token)
    return reused
  }

  private fun skipTrivia() {
    current = tokens.significantFrom(current)
  }

  private fun rawTokenType(): IElementType? {
    if (eof()) return null
    return tokens.type(current)
  }

  private fun rawTypeAhead(steps: Int): IElementType? {
    var token = tokens.significantFrom(current)
    repeat(steps) {
      token = tokens.significantFrom(token + 1)
    }
    return tokens.typeOrNull(token)
  }

  private fun joined(
    type: IElementType?,
    next: Int
  ): IElementType? = when {
    type === KtTokens.QUEST -> when (rawLookup(next)) {
      KtTokens.DOT -> KtTokens.SAFE_ACCESS
      KtTokens.COLON -> KtTokens.ELVIS
      else -> type
    }
    type === KtTokens.EXCL && rawLookup(next) === KtTokens.EXCL -> KtTokens.EXCLEXCL
    else -> type
  }

  private fun advanceRaw() {
    if (eof()) return
    atSignificantToken = false
    current++
  }

  override fun getTokenType(): IElementType? {
    val type = rawTokenType()
    return when {
      joining.isEnabled -> joined(
        type = type,
        next = 1
      )
      else -> type
    }
  }

  override fun advanceLexer() {
    if (!joining.isEnabled) return advanceRaw()
    val type = getTokenType()
    if (!type.isJoined()) return advanceRaw()
    val marker = mark()
    advanceRaw()
    advanceRaw()
    marker.collapse(checkNotNull(type))
  }

  override fun getTokenText(): String? {
    if (eof()) return null
    val type = getTokenType()
    return when {
      type === KtTokens.ELVIS -> "?:"
      type === KtTokens.SAFE_ACCESS -> "?."
      else -> source.substring(tokens.start(current), tokens.start(current + 1))
    }
  }

  override fun lookAhead(steps: Int): IElementType? = when {
    !joining.isEnabled -> rawTypeAhead(steps)
    getTokenType().isJoined() -> rawTypeAhead(steps + 1)
    else -> joined(
      type = rawTypeAhead(steps),
      next = 2
    )
  }

  override fun rawLookup(steps: Int): IElementType? = tokens.typeOrNull(current + steps)

  override fun rawTokenTypeStart(steps: Int): Int {
    val token = current + steps
    return when {
      token < 0 -> -1
      token >= tokens.size -> source.length
      else -> tokens.start(token)
    }
  }

  override fun rawTokenIndex(): Int = current

  override fun getCurrentOffset(): Int {
    eof()
    return tokens.start(current)
  }

  override fun eof(): Boolean {
    if (!atSignificantToken) {
      atSignificantToken = true
      skipTrivia()
    }
    return current >= tokens.size
  }

  override fun remapCurrentToken(type: IElementType) {
    tokens.remap(current, type)
  }

  override fun mark(): PsiBuilder.Marker {
    if (first != null) skipTrivia()
    val marker = marker(current)
    if (first == null) first = marker
    insertLast(marker)
    return marker
  }

  override fun error(message: String) {
    val previous = last
    if (previous !is ErrorEdge || previous.token != current) {
      insertLast(ErrorEdge(current))
    }
  }

  override fun newlineBeforeCurrentToken(): Boolean = newlines.isEnabled && (eof() || tokens.isAfterNewline(current))

  override fun disableNewlines() {
    newlines.push(false)
  }

  override fun enableNewlines() {
    newlines.push(true)
  }

  override fun restoreNewlinesState() {
    newlines.pop()
  }

  override fun disableJoiningComplexTokens() {
    joining.push(false)
  }

  override fun enableJoiningComplexTokens() {
    joining.push(true)
  }

  override fun restoreJoiningComplexTokensState() {
    joining.pop()
  }

  override fun isWhitespaceOrComment(
    elementType: IElementType
  ): Boolean = isTrivia(elementType)

  override fun getOriginalText(): CharSequence = source

  override fun getProject(): Project = unused()

  override fun setTokenTypeRemapper(
    remapper: ITokenTypeRemapper?
  ): Unit = unused()

  override fun setWhitespaceSkippedCallback(
    callback: WhitespaceSkippedCallback?
  ): Unit = unused()

  override fun setDebugMode(dbgMode: Boolean): Unit = unused()

  override fun enforceCommentTokens(tokens: TokenSet): Unit = unused()

  override fun getLatestDoneMarker(): LighterASTNode? = unused()

  override fun getTreeBuilt(): ASTNode = unused()

  override fun getLightTree(): FlyweightCapableTreeStructure<LighterASTNode> = unused()

  override fun <T> getUserData(key: Key<T>): T? = null

  override fun <T> putUserData(key: Key<T>, value: T?): Unit = unused()

  private fun unused(): Nothing = throw UnsupportedOperationException("not used by the Kotlin parser")

  private open class Edge(var token: Int) {
    var previous: Edge? = null

    var next: Edge? = null

    var binder: WhitespacesAndCommentsBinder? = null
  }

  private class ErrorEdge(token: Int) : Edge(token)

  private inner class Marker(token: Int) : Edge(token), PsiBuilder.Marker {
    var type: IElementType? = null

    var end: Edge? = null

    var isCollapsed = false

    override fun precede(): PsiBuilder.Marker = marker(token).also {
      insertBefore(
        edge = it,
        next = this
      )
    }

    override fun drop() {
      end?.let(::remove)
      remove(this)
      next = dropped
      dropped = this
    }

    fun reset(token: Int) {
      this.token = token
      previous = null
      next = null
      binder = null
      type = null
      end = null
      isCollapsed = false
    }

    override fun rollbackTo() {
      current = token
      atSignificantToken = true
      last = previous
      when (val previous = previous) {
        null -> first = null
        else -> previous.next = null
      }
    }

    override fun done(type: IElementType) {
      complete(
        type = type,
        before = null
      )
    }

    override fun doneBefore(
      type: IElementType,
      before: PsiBuilder.Marker
    ) {
      complete(
        type = type,
        before = before as Marker
      )
    }

    override fun collapse(type: IElementType) {
      done(type)
      isCollapsed = true
    }

    override fun error(message: String) {
      done(TokenType.ERROR_ELEMENT)
    }

    override fun errorBefore(
      message: String,
      before: PsiBuilder.Marker
    ) {
      doneBefore(TokenType.ERROR_ELEMENT, before)
    }

    override fun setCustomEdgeTokenBinders(
      left: WhitespacesAndCommentsBinder?,
      right: WhitespacesAndCommentsBinder?
    ) {
      if (left != null) binder = left
      if (right != null) end?.binder = right
    }

    override fun getTokenType(): IElementType? = type

    override fun getStartOffset(): Int = tokens.start(token)

    override fun getEndOffset(): Int = tokens.start(end?.token ?: token)

    private fun complete(type: IElementType, before: Marker?) {
      this.type = type
      val edge = Edge(before?.token ?: current)
      end = edge
      when (before) {
        null -> insertLast(edge)
        else -> insertBefore(
          edge = edge,
          next = before
        )
      }
      if (type.isLeftBound && tokens.significantFrom(token) >= edge.token) {
        binder = LeftBound
      }
    }
  }

  private object LeftBound : WhitespacesAndCommentsBinder {
    override fun getEdgePosition(
      tokens: List<IElementType>,
      atStreamEdge: Boolean,
      getter: WhitespacesAndCommentsBinder.TokenTextGetter
    ): Int = 0
  }

  private class StateStack {
    private var states = BooleanArray(16)
    private var size = 1

    var isEnabled = true
      private set

    init {
      states[0] = true
    }

    fun push(enabled: Boolean) {
      if (size == states.size) {
        states = states.copyOf(size * 2)
      }
      states[size++] = enabled
      isEnabled = enabled
    }

    fun pop() {
      size--
      isEnabled = states[size - 1]
    }
  }
}

private fun IElementType?.isJoined() =
    this === KtTokens.SAFE_ACCESS ||
    this === KtTokens.ELVIS ||
    this === KtTokens.EXCLEXCL
