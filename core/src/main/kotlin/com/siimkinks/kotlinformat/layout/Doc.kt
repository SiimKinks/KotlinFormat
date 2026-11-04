package com.siimkinks.kotlinformat.layout

/**
 * Layout document in the Wadler/Oppen style. A [Group] is printed flat when it fits in the remaining width,
 * otherwise every [Line] directly inside it breaks.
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

  data class Indent(val amount: Int, val doc: Doc) : Doc

  /** Indents line breaks inside [doc] to the indentation of the line [doc] starts on, ignoring enclosing [Indent]s. */
  data class AtLineIndent(val doc: Doc) : Doc

  data class Concat(val parts: List<Doc>) : Doc

  /**
   * [shortDoc] when the current line holds at most [maxWidth] columns after its indentation, otherwise [longDoc].
   * Measured as if [longDoc] were chosen.
   */
  data class IfShortLine(
    val maxWidth: Int,
    val shortDoc: Doc,
    val longDoc: Doc
  ) : Doc

  /**
   * [flatDoc] when [measure] printed flat fits in the rest of the line and every group in [breakWith] is flat.
   * Otherwise [breakDoc].
   */
  data class IfFits(
    val measure: Doc,
    val flatDoc: Doc,
    val breakDoc: Doc,
    val breakWith: List<GroupId> = emptyList()
  ) : Doc

  /** [IfGroupBreaks] picks its content by the mode of the group with the same [id]. */
  data class IfGroupBreaks(
    val id: GroupId,
    val breakDoc: Doc,
    val flatDoc: Doc
  ) : Doc

  /** Breaks when it doesn't fit, when [forceBreak] is set, or when any group in [breakWith] has broken. */
  data class Group(
    val doc: Doc,
    val forceBreak: Boolean = false,
    val id: GroupId? = null,
    val breakWith: List<GroupId> = emptyList()
  ) : Doc {
    val hasHardBreak = forceBreak || doc.containsHardBreak()
  }
}

internal fun Doc.containsHardBreak(): Boolean = when (this) {
  is Doc.Text, is Doc.Line, is Doc.IfBreak -> false
  is Doc.IfGroupBreaks -> flatDoc.containsHardBreak()
  is Doc.Verbatim -> '\n' in text
  Doc.HardLine -> true
  is Doc.Indent -> doc.containsHardBreak()
  is Doc.AtLineIndent -> doc.containsHardBreak()
  is Doc.Concat -> parts.any(Doc::containsHardBreak)
  is Doc.IfShortLine -> shortDoc.containsHardBreak() || longDoc.containsHardBreak()
  is Doc.IfFits -> flatDoc.containsHardBreak()
  is Doc.Group -> hasHardBreak
}

/** Identity of a [Doc.Group] that an [Doc.IfGroupBreaks] printed after it refers to. */
internal class GroupId

internal fun concat(vararg parts: Doc): Doc = Doc.Concat(parts.toList())

internal fun text(text: String): Doc = Doc.Text(text)

internal fun group(vararg parts: Doc, forceBreak: Boolean = false): Doc = Doc.Group(
  doc = Doc.Concat(parts.toList()),
  forceBreak = forceBreak
)

internal fun indent(amount: Int, vararg parts: Doc): Doc = Doc.Indent(
  amount = amount,
  doc = Doc.Concat(parts.toList())
)

internal val line: Doc = Doc.Line()

internal val softLine: Doc = Doc.Line(flat = "")

internal val blankLine: Doc = Doc.Concat(listOf(Doc.HardLine, Doc.HardLine))
