package com.siimkinks.kotlinformat.layout

/**
 * Layout document in the Wadler/Oppen style. A [Group] is printed flat when it fits in the remaining width, otherwise
 * every [Line] directly inside it breaks.
 */
internal sealed interface Doc {
  /** Single-line text. */
  data class Text(val text: String) : Doc {
    init {
      require('\n' !in text) { "Text must not contain line breaks, use Verbatim" }
    }
  }

  /** Text printed exactly as given, including line breaks, such as multi-line string literals. */
  data class Verbatim(val text: String) : Doc

  /** A possible line break. Printed as [flat] when its group fits, otherwise as a newline plus indentation. */
  data class Line(val flat: String = " ") : Doc

  /** [doc] when the enclosing group breaks, nothing when it is flat. */
  data class IfBreak(val doc: Doc) : Doc

  /** A mandatory line break. Forces every enclosing group to break. */
  data object HardLine : Doc

  data class Indent(
    val amount: Int,
    val doc: Doc
  ) : Doc

  /** Indents line breaks inside [doc] to the indentation of the line [doc] starts on, ignoring enclosing [Indent]s. */
  data class AtLineIndent(val doc: Doc) : Doc

  data class AtColumn(val doc: Doc) : Doc

  data class Mark(val id: MarkId) : Doc

  data class IfBrokenSince(
    val id: MarkId,
    val breakDoc: Doc,
    val flatDoc: Doc
  ) : Doc

  data class Concat(val parts: List<Doc>) : Doc

  /**
   * [shortDoc] when the current line holds at most [maxWidth] columns after its indentation, otherwise [longDoc].
   * Measured as if [longDoc] were chosen, unless [measureExactly] is set.
   */
  data class IfShortLine(
    val maxWidth: Int,
    val shortDoc: Doc,
    val longDoc: Doc,
    val measureExactly: Boolean = false
  ) : Doc

  data class ShortFirstLine(
    val maxWidth: Int,
    val doc: Doc
  ) : Doc

  /**
   * [flatDoc] when [measure] printed flat fits in the rest of the line and every group in [breakWith] is flat.
   * Otherwise [breakDoc]. A [lastResort] one counts as [flatDoc] when a group that isn't a last resort measures whether
   * it fits, so that group breaks first.
   */
  data class IfFits(
    val measure: Doc,
    val flatDoc: Doc,
    val breakDoc: Doc,
    val breakWith: List<GroupId> = emptyList(),
    val lastResort: Boolean = false
  ) : Doc

  /**
   * [IfGroupBreaks] picks its content by the mode of the group with the same [id]. Before that group is printed, a
   * group that measures whether it fits counts this as [undecidedDoc], or as [flatDoc] printed flat when there is none.
   */
  data class IfGroupBreaks(
    val id: GroupId,
    val breakDoc: Doc,
    val flatDoc: Doc,
    val undecidedDoc: Doc? = null
  ) : Doc

  /**
   * Breaks when it doesn't fit, when [forceBreak] is set, or when any group in [breakWith] has broken. A [lastResort]
   * group counts as flat when an earlier group measures whether it fits, so the earlier group breaks first.
   */
  data class Group(
    val doc: Doc,
    val forceBreak: Boolean = false,
    val id: GroupId? = null,
    val breakWith: List<GroupId> = emptyList(),
    val lastResort: Boolean = false,
    val alignedOnBreak: Int? = null
  ) : Doc {
    val hasHardBreak = forceBreak || doc.containsHardBreak()
  }
}

internal fun Doc.containsHardBreak(): Boolean = when (this) {
  is Doc.Concat -> parts.any(Doc::containsHardBreak)
  is Doc.Group -> hasHardBreak
  is Doc.Text,
  is Doc.Line,
  is Doc.IfBreak,
  is Doc.Mark -> false
  is Doc.HardLine -> true
  is Doc.IfGroupBreaks -> flatDoc.containsHardBreak()
  is Doc.IfBrokenSince -> flatDoc.containsHardBreak()
  is Doc.Verbatim -> '\n' in text
  is Doc.Indent -> doc.containsHardBreak()
  is Doc.AtLineIndent -> doc.containsHardBreak()
  is Doc.AtColumn -> doc.containsHardBreak()
  is Doc.IfShortLine -> shortDoc.containsHardBreak() || longDoc.containsHardBreak()
  is Doc.ShortFirstLine -> doc.containsHardBreak()
  is Doc.IfFits -> flatDoc.containsHardBreak()
}

internal fun Doc.flat(): Doc = when (this) {
  is Doc.Text,
  is Doc.Verbatim,
  is Doc.HardLine,
  is Doc.Mark -> this
  is Doc.Line -> Doc.Text(flat)
  is Doc.IfBreak -> emptyDoc
  is Doc.Indent -> copy(doc = doc.flat())
  is Doc.AtLineIndent -> copy(doc = doc.flat())
  is Doc.AtColumn -> copy(doc = doc.flat())
  is Doc.Concat -> Doc.Concat(parts.map(Doc::flat))
  is Doc.IfShortLine -> copy(
    shortDoc = shortDoc.flat(),
    longDoc = longDoc.flat()
  )
  is Doc.ShortFirstLine -> copy(doc = doc.flat())
  is Doc.IfFits -> flatDoc.flat()
  is Doc.IfGroupBreaks -> copy(
    breakDoc = breakDoc.flat(),
    flatDoc = flatDoc.flat(),
    undecidedDoc = undecidedDoc?.flat()
  )
  is Doc.IfBrokenSince -> copy(
    breakDoc = breakDoc.flat(),
    flatDoc = flatDoc.flat()
  )
  is Doc.Group -> doc.flat()
}

/** Identity of a [Doc.Group] that an [Doc.IfGroupBreaks] printed after it refers to. */
internal class GroupId

internal class MarkId

internal fun concat(vararg parts: Doc): Doc = Doc.Concat(parts.asList())

internal fun text(text: String): Doc = Doc.Text(text)

internal fun group(
  vararg parts: Doc,
  forceBreak: Boolean = false
): Doc = Doc.Group(
  doc = Doc.Concat(parts.asList()),
  forceBreak = forceBreak
)

internal fun indent(
  amount: Int,
  vararg parts: Doc
): Doc = Doc.Indent(
  amount = amount,
  doc = Doc.Concat(parts.asList())
)

internal val line: Doc = Doc.Line()

internal val softLine: Doc = Doc.Line(flat = "")

internal val blankLine: Doc = Doc.Concat(listOf(Doc.HardLine, Doc.HardLine))

internal val emptyDoc: Doc = Doc.Concat(emptyList())

internal fun Doc.withBrokenGroup(
  id: GroupId
): Doc = when (this) {
  is Doc.Group -> when (this.id) {
    id -> copy(forceBreak = true)
    else -> copy(doc = doc.withBrokenGroup(id))
  }
  is Doc.Concat -> Doc.Concat(parts.map { it.withBrokenGroup(id) })
  is Doc.IfBreak -> copy(doc = doc.withBrokenGroup(id))
  is Doc.Indent -> copy(doc = doc.withBrokenGroup(id))
  is Doc.AtLineIndent -> copy(doc = doc.withBrokenGroup(id))
  is Doc.AtColumn -> copy(doc = doc.withBrokenGroup(id))
  is Doc.IfBrokenSince -> copy(
    breakDoc = breakDoc.withBrokenGroup(id),
    flatDoc = flatDoc.withBrokenGroup(id)
  )
  is Doc.IfShortLine -> copy(
    shortDoc = shortDoc.withBrokenGroup(id),
    longDoc = longDoc.withBrokenGroup(id)
  )
  is Doc.ShortFirstLine -> copy(doc = doc.withBrokenGroup(id))
  is Doc.IfFits -> copy(
    flatDoc = flatDoc.withBrokenGroup(id),
    breakDoc = breakDoc.withBrokenGroup(id)
  )
  is Doc.IfGroupBreaks -> copy(
    breakDoc = breakDoc.withBrokenGroup(id),
    flatDoc = flatDoc.withBrokenGroup(id),
    undecidedDoc = undecidedDoc?.withBrokenGroup(id)
  )
  is Doc.Text,
  is Doc.Verbatim,
  is Doc.Line,
  is Doc.HardLine,
  is Doc.Mark -> this
}
