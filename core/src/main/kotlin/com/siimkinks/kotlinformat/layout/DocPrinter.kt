package com.siimkinks.kotlinformat.layout

/** Prints a [Doc] within [maxWidth] columns. Never emits trailing whitespace. */
internal class DocPrinter(private val maxWidth: Int) {
  class Printed(
    val text: String,
    private val brokenGroups: Set<GroupId>
  ) {
    fun broke(id: GroupId): Boolean = id in brokenGroups
  }

  private enum class Mode { FLAT, BREAK }

  private class Command(
    val indent: Int,
    val mode: Mode,
    val doc: Doc
  ) {
    fun with(doc: Doc) = Command(
      indent = indent,
      mode = mode,
      doc = doc
    )
  }

  fun print(doc: Doc): String = layout(doc).text

  fun layout(doc: Doc): Printed {
    val groupModes = HashMap<GroupId, Mode>()
    val marks = HashMap<MarkId, Int>()
    val out = StringBuilder()
    var lines = 0
    var column = 0
    var pendingIndent = 0
    var lineIndent = 0
    val stack = ArrayDeque<Command>()
    stack.addLast(
      Command(
        indent = 0,
        mode = Mode.BREAK,
        doc = doc
      )
    )

    fun write(value: String) {
      if (value.isEmpty()) return
      if (pendingIndent > 0) {
        repeat(pendingIndent) { out.append(' ') }
        column = pendingIndent
        pendingIndent = 0
      }
      out.append(value)
      lines += value.count { it == '\n' }
      val lastBreak = value.lastIndexOf('\n')
      column = when {
        lastBreak < 0 -> column + value.length
        else -> value.length - lastBreak - 1
      }
    }

    fun newline(indent: Int) {
      while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
      out.append('\n')
      lines++
      column = 0
      pendingIndent = indent
      lineIndent = indent
    }

    fun brokenSince(id: MarkId) = marks[id]?.let { it < lines } == true

    while (stack.isNotEmpty()) {
      val command = stack.removeLast()
      when (val current = command.doc) {
        is Doc.Text -> write(current.text)
        is Doc.Verbatim -> write(current.text)
        is Doc.Line -> when (command.mode) {
          Mode.FLAT -> write(current.flat)
          Mode.BREAK -> newline(command.indent)
        }
        Doc.HardLine -> newline(command.indent)
        is Doc.IfBreak -> if (command.mode == Mode.BREAK) stack.addLast(command.with(current.doc))
        is Doc.Mark -> marks[current.id] = lines
        is Doc.IfBrokenSince -> stack.addLast(
          command.with(
            when {
              brokenSince(current.id) -> current.breakDoc
              else -> current.flatDoc
            }
          )
        )
        is Doc.IfGroupBreaks -> stack.addLast(
          command.with(
            when (groupModes[current.id]) {
              Mode.BREAK -> current.breakDoc
              else -> current.flatDoc
            }
          )
        )
        is Doc.Indent -> stack.addLast(
          Command(
            indent = command.indent + current.amount,
            mode = command.mode,
            doc = current.doc
          )
        )
        is Doc.AtLineIndent -> stack.addLast(
          Command(
            indent = when (val start = out.lastIndexOf("\n") + 1) {
              out.length -> pendingIndent
              else -> (start until out.length).takeWhile { out[it] == ' ' }.size
            },
            mode = command.mode,
            doc = current.doc
          )
        )
        is Doc.AtColumn -> stack.addLast(
          Command(
            indent = maxOf(column, pendingIndent),
            mode = command.mode,
            doc = current.doc
          )
        )
        is Doc.Concat -> current.parts
          .asReversed()
          .forEach { stack.addLast(command.with(it)) }
        is Doc.IfFits -> {
          val flat = current.breakWith.none { groupModes[it] == Mode.BREAK } && fits(
            doc = current.measure,
            rest = ArrayDeque(),
            width = maxWidth - maxOf(column, pendingIndent),
            groupModes = groupModes,
            brokenSince = ::brokenSince,
            lineIndent = lineIndent
          )
          stack.addLast(
            command.with(
              when {
                flat -> current.flatDoc
                else -> current.breakDoc
              }
            )
          )
        }
        is Doc.IfShortLine -> stack.addLast(
          command.with(
            when {
              pendingIndent == 0 && column - lineIndent <= current.maxWidth -> current.shortDoc
              else -> current.longDoc
            }
          )
        )
        is Doc.ShortFirstLine -> stack.addLast(command.with(current.doc))
        is Doc.Group -> {
          val brokenWith = current.breakWith.any { groupModes[it] == Mode.BREAK }
          val flat = !brokenWith && (
            command.mode == Mode.FLAT || !current.hasHardBreak && fits(
              doc = current.doc,
              rest = stack,
              width = maxWidth - maxOf(column, pendingIndent),
              groupModes = groupModes,
              brokenSince = ::brokenSince,
              lineIndent = lineIndent,
              lastResort = current.lastResort,
              alignedLimit = current.alignedOnBreak?.let { command.indent + it }
            )
          )
          val mode = when {
            flat -> Mode.FLAT
            else -> Mode.BREAK
          }
          current.id?.let { groupModes[it] = mode }
          stack.addLast(
            Command(
              indent = command.indent,
              mode = mode,
              doc = current.doc
            )
          )
        }
      }
    }
    return Printed(
      text = out.toString(),
      brokenGroups = groupModes.filterValues { it == Mode.BREAK }.keys
    )
  }

  /** Whether [doc] printed flat, followed by the rest of the line, fits in [width] columns. */
  private fun fits(
    doc: Doc,
    rest: ArrayDeque<Command>,
    width: Int,
    groupModes: Map<GroupId, Mode>,
    brokenSince: (MarkId) -> Boolean,
    lineIndent: Int,
    lastResort: Boolean = false,
    alignedLimit: Int? = null
  ): Boolean {
    var remaining = width
    var firstLineWidth: Int? = null
    var alignedColumn: Int? = null
    val pending = ArrayDeque<Pair<Mode, Doc>>()
    pending.addLast(Mode.FLAT to doc)
    var restIndex = rest.lastIndex
    fun short(extra: Int = 0) = firstLineWidth.let { it == null || maxWidth - remaining - lineIndent + extra <= it }
    while (remaining >= 0) {
      if (pending.isEmpty()) {
        if (restIndex < 0) return true
        val next = rest[restIndex--]
        pending.addLast(next.mode to next.doc)
      }
      val (mode, current) = pending.removeLast()
      if (current === firstLineEnd) {
        if (!short()) return false
        firstLineWidth = null
        continue
      }
      if (current === alignedEnd) {
        alignedColumn = null
        continue
      }
      when (current) {
        is Doc.Text -> remaining -= current.text.length
        is Doc.Verbatim -> {
          val firstBreak = current.text.indexOf('\n')
          if (firstBreak >= 0) return remaining >= firstBreak && short(firstBreak)
          remaining -= current.text.length
        }
        is Doc.Line -> when (mode) {
          Mode.FLAT -> remaining -= current.flat.length
          Mode.BREAK -> return short()
        }
        Doc.HardLine -> when (val column = alignedColumn) {
          null -> return short()
          else -> {
            if (!short()) return false
            firstLineWidth = null
            remaining = maxWidth - column
          }
        }
        is Doc.IfBreak -> if (mode == Mode.BREAK) pending.addLast(mode to current.doc)
        is Doc.Mark -> Unit
        is Doc.IfBrokenSince -> pending.addLast(
          when {
            brokenSince(current.id) -> mode to current.breakDoc
            else -> mode to current.flatDoc
          }
        )
        is Doc.IfGroupBreaks -> pending.addLast(
          when (groupModes[current.id]) {
            Mode.BREAK -> mode to current.breakDoc
            Mode.FLAT -> mode to current.flatDoc
            null -> current.undecidedDoc?.let { mode to it } ?: (Mode.FLAT to current.flatDoc)
          }
        )
        is Doc.Indent -> pending.addLast(mode to current.doc)
        is Doc.AtLineIndent -> pending.addLast(mode to current.doc)
        is Doc.AtColumn -> {
          val column = maxWidth - remaining
          if (alignedLimit != null && alignedColumn == null && column > alignedLimit) {
            alignedColumn = column
            pending.addLast(mode to alignedEnd)
          }
          pending.addLast(mode to current.doc)
        }
        is Doc.Concat -> current.parts
          .asReversed()
          .forEach { pending.addLast(mode to it) }
        is Doc.IfShortLine -> pending.addLast(
          when {
            current.measureExactly && maxWidth - remaining - lineIndent <= current.maxWidth -> mode to current.shortDoc
            else -> mode to current.longDoc
          }
        )
        is Doc.ShortFirstLine -> when (firstLineWidth) {
          null -> {
            firstLineWidth = current.maxWidth
            pending.addLast(mode to firstLineEnd)
            pending.addLast(Mode.FLAT to current.doc)
          }
          else -> pending.addLast(mode to current.doc)
        }
        is Doc.IfFits -> when {
          current.breakWith.any { groupModes[it] == Mode.BREAK } -> pending.addLast(mode to current.breakDoc)
          current.lastResort && !lastResort -> pending.addLast(mode to current.flatDoc)
          fits(
            doc = current.measure,
            rest = ArrayDeque(),
            width = remaining,
            groupModes = groupModes,
            brokenSince = brokenSince,
            lineIndent = lineIndent
          ) -> pending.addLast(mode to current.flatDoc)
          mode == Mode.FLAT -> return false
          else -> pending.addLast(mode to current.breakDoc)
        }
        is Doc.Group -> {
          val groupMode = when {
            current.hasHardBreak || current.breakWith.any { groupModes[it] == Mode.BREAK } -> Mode.BREAK
            current.lastResort -> Mode.FLAT
            else -> mode
          }
          pending.addLast(groupMode to current.doc)
        }
      }
    }
    return false
  }
}

private val firstLineEnd: Doc = Doc.Concat(emptyList())

private val alignedEnd: Doc = Doc.Concat(emptyList())
