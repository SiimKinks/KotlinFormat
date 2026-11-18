package com.siimkinks.kotlinformat.layout

/** Prints a [Doc] within [maxWidth] columns. Never emits trailing whitespace. */
internal class DocPrinter(private val maxWidth: Int) {
  class Printed(
    val text: String,
    private val brokenGroups: Set<GroupId>
  ) {
    fun broke(id: GroupId): Boolean = id in brokenGroups
  }

  fun print(doc: Doc): String = layout(doc).text

  fun layout(doc: Doc): Printed = Run(maxWidth).print(doc)

  private enum class Mode {
    FLAT,
    BREAK
  }

  private class Run(private val maxWidth: Int) {
    private val groupModes = HashMap<GroupId, Mode>()
    private val marks = HashMap<MarkId, Int>()
    private val out = StringBuilder()
    private var lines = 0
    private var column = 0
    private var pendingIndent = 0
    private var lineIndent = 0

    private var lineStart = 0
    private var docs = arrayOfNulls<Doc>(INITIAL_CAPACITY)
    private var indents = IntArray(INITIAL_CAPACITY)
    private var broken = BooleanArray(INITIAL_CAPACITY)
    private var size = 0

    private var pending = arrayOfNulls<Doc>(INITIAL_CAPACITY)
    private var pendingBroken = BooleanArray(INITIAL_CAPACITY)
    private var pendingSize = 0

    fun print(doc: Doc): Printed {
      push(
        doc = doc,
        indent = 0,
        isBroken = true
      )
      while (size > 0) {
        val index = --size
        val current = docs[index]!!
        val indent = indents[index]
        val isBroken = broken[index]
        when (current) {
          is Doc.Concat -> {
            val parts = current.parts
            for (part in parts.lastIndex downTo 0) {
              push(
                doc = parts[part],
                indent = indent,
                isBroken = isBroken
              )
            }
          }
          is Doc.Text -> writeText(current.text)
          is Doc.Line -> when {
            isBroken -> newline(indent)
            else -> write(current.flat)
          }
          is Doc.Group -> {
            val flat = !anyBroken(current.breakWith) &&
                (
                  !isBroken ||
                  (
                    !current.hasHardBreak &&
                    fits(
                      doc = current.doc,
                      withRest = true,
                      width = maxWidth - maxOf(column, pendingIndent),
                      lastResort = current.lastResort,
                      alignedLimit = current
                        .alignedOnBreak
                        ?.let { indent + it }
                        ?: Int.MAX_VALUE
                    )
                  )
                )
            val mode = when {
              flat -> Mode.FLAT
              else -> Mode.BREAK
            }
            current.id?.let {
              groupModes[it] = mode
            }
            push(
              doc = current.doc,
              indent = indent,
              isBroken = !flat
            )
          }
          is Doc.Indent -> push(
            doc = current.doc,
            indent = indent + current.amount,
            isBroken = isBroken
          )
          is Doc.HardLine -> newline(indent)
          is Doc.IfGroupBreaks -> push(
            doc = when (groupModes[current.id]) {
              Mode.BREAK -> current.breakDoc
              else -> current.flatDoc
            },
            indent = indent,
            isBroken = isBroken
          )
          is Doc.IfFits -> {
            val flat = !anyBroken(current.breakWith) &&
                fits(
                  doc = current.measure,
                  withRest = false,
                  width = maxWidth - maxOf(column, pendingIndent)
                )
            push(
              doc = when {
                flat -> current.flatDoc
                else -> current.breakDoc
              },
              indent = indent,
              isBroken = isBroken
            )
          }
          is Doc.IfBreak -> if (isBroken) {
            push(
              doc = current.doc,
              indent = indent,
              isBroken = true
            )
          }
          is Doc.Verbatim -> write(current.text)
          is Doc.Mark -> marks[current.id] = lines
          is Doc.IfBrokenSince -> push(
            doc = when {
              brokenSince(current.id) -> current.breakDoc
              else -> current.flatDoc
            },
            indent = indent,
            isBroken = isBroken
          )
          is Doc.AtLineIndent -> push(
            doc = current.doc,
            indent = when (lineStart) {
              out.length -> pendingIndent
              else -> {
                var end = lineStart
                while (end < out.length && out[end] == ' ') {
                  end++
                }
                end - lineStart
              }
            },
            isBroken = isBroken
          )
          is Doc.AtColumn -> push(
            doc = current.doc,
            indent = maxOf(column, pendingIndent),
            isBroken = isBroken
          )
          is Doc.IfShortLine -> push(
            doc = when {
              pendingIndent == 0 && column - lineIndent <= current.maxWidth -> current.shortDoc
              else -> current.longDoc
            },
            indent = indent,
            isBroken = isBroken
          )
          is Doc.ShortFirstLine -> push(
            doc = current.doc,
            indent = indent,
            isBroken = isBroken
          )
        }
      }
      return Printed(
        text = out.toString(),
        brokenGroups = groupModes
          .filterValues { it == Mode.BREAK }
          .keys
      )
    }

    private fun push(doc: Doc, indent: Int, isBroken: Boolean) {
      if (size == docs.size) {
        docs = docs.copyOf(size * 2)
        indents = indents.copyOf(size * 2)
        broken = broken.copyOf(size * 2)
      }
      docs[size] = doc
      indents[size] = indent
      broken[size] = isBroken
      size++
    }

    private fun anyBroken(ids: List<GroupId>): Boolean {
      for (index in ids.indices) {
        if (groupModes[ids[index]] == Mode.BREAK) return true
      }
      return false
    }

    private fun brokenSince(id: MarkId) = marks[id]?.let { it < lines } == true

    private fun writeIndent() {
      if (pendingIndent > 0) {
        repeat(pendingIndent) {
          out.append(' ')
        }
        column = pendingIndent
        pendingIndent = 0
      }
    }

    private fun writeText(value: String) {
      if (value.isEmpty()) return
      writeIndent()
      out.append(value)
      column += value.length
    }

    private fun write(value: String) {
      if (value.isEmpty()) return
      writeIndent()
      out.append(value)
      val lastBreak = value.lastIndexOf('\n')
      when {
        lastBreak < 0 -> column += value.length
        else -> {
          lines += value.count { it == '\n' }
          column = value.length - lastBreak - 1
          lineStart = out.length - column
        }
      }
    }

    private fun newline(indent: Int) {
      while (out.isNotEmpty() && out[out.length - 1] == ' ') {
        out.setLength(out.length - 1)
      }
      out.append('\n')
      lines++
      lineStart = out.length
      column = 0
      pendingIndent = indent
      lineIndent = indent
    }

    private fun Int.leavesShortLine(maxFirstLine: Int) = maxWidth - this - lineIndent <= maxFirstLine

    private fun Doc.pushPending(isBroken: Boolean) {
      if (pendingSize == pending.size) {
        pending = pending.copyOf(pendingSize * 2)
        pendingBroken = pendingBroken.copyOf(pendingSize * 2)
      }
      pending[pendingSize] = this
      pendingBroken[pendingSize] = isBroken
      pendingSize++
    }

    private fun fits(
      doc: Doc,
      withRest: Boolean,
      width: Int,
      lastResort: Boolean = false,
      alignedLimit: Int = Int.MAX_VALUE
    ): Boolean {
      val base = pendingSize
      val fits = measure(
        doc = doc,
        base = base,
        withRest = withRest,
        width = width,
        lastResort = lastResort,
        alignedLimit = alignedLimit
      )
      pendingSize = base
      return fits
    }

    private fun measure(
      doc: Doc,
      base: Int,
      withRest: Boolean,
      width: Int,
      lastResort: Boolean,
      alignedLimit: Int
    ): Boolean {
      var remaining = width
      var hasFirstLine = false
      var firstLineWidth = 0
      var hasAligned = false
      var alignedColumn = 0
      doc.pushPending(false)
      var restIndex = when {
        withRest -> size - 1
        else -> -1
      }
      while (remaining >= 0) {
        if (pendingSize == base) {
          if (restIndex < 0) return true
          docs[restIndex]!!.pushPending(broken[restIndex])
          restIndex--
        }
        val index = --pendingSize
        val current = pending[index]!!
        val isBroken = pendingBroken[index]
        if (current === firstLineEnd) {
          if (hasFirstLine && !remaining.leavesShortLine(firstLineWidth)) {
            return false
          }
          hasFirstLine = false
          continue
        }
        if (current === alignedEnd) {
          hasAligned = false
          continue
        }
        when (current) {
          is Doc.Concat -> {
            val parts = current.parts
            for (part in parts.lastIndex downTo 0) {
              parts[part].pushPending(isBroken)
            }
          }
          is Doc.Text -> remaining -= current.text.length
          is Doc.Line -> when {
            isBroken -> return !hasFirstLine || remaining.leavesShortLine(firstLineWidth)
            else -> remaining -= current.flat.length
          }
          is Doc.Group -> {
            val groupBroken = when {
              current.hasHardBreak || anyBroken(current.breakWith) -> true
              current.lastResort -> false
              else -> isBroken
            }
            current.doc.pushPending(groupBroken)
          }
          is Doc.Indent -> current.doc.pushPending(isBroken)
          is Doc.HardLine -> when {
            !hasAligned -> return !hasFirstLine || remaining.leavesShortLine(firstLineWidth)
            else -> {
              if (hasFirstLine && !remaining.leavesShortLine(firstLineWidth)) {
                return false
              }
              hasFirstLine = false
              remaining = maxWidth - alignedColumn
            }
          }
          is Doc.IfGroupBreaks -> when (groupModes[current.id]) {
            Mode.BREAK -> current.breakDoc.pushPending(isBroken)
            Mode.FLAT -> current.flatDoc.pushPending(isBroken)
            null -> when (val undecided = current.undecidedDoc) {
              null -> current.flatDoc.pushPending(false)
              else -> undecided.pushPending(isBroken)
            }
          }
          is Doc.IfFits -> when {
            anyBroken(current.breakWith) -> current.breakDoc.pushPending(isBroken)
            current.lastResort && !lastResort -> current.flatDoc.pushPending(isBroken)
            fits(
              doc = current.measure,
              withRest = false,
              width = remaining
            ) -> current.flatDoc.pushPending(isBroken)
            !isBroken -> return false
            else -> current.breakDoc.pushPending(true)
          }
          is Doc.IfBreak -> if (isBroken) current.doc.pushPending(true)
          is Doc.Verbatim -> {
            val firstBreak = current.text.indexOf('\n')
            if (firstBreak >= 0) {
              return remaining >= firstBreak &&
                  (!hasFirstLine || (remaining - firstBreak).leavesShortLine(firstLineWidth))
            }
            remaining -= current.text.length
          }
          is Doc.Mark -> Unit
          is Doc.IfBrokenSince -> when {
            brokenSince(current.id) -> current.breakDoc.pushPending(isBroken)
            else -> current.flatDoc.pushPending(isBroken)
          }
          is Doc.AtLineIndent -> current.doc.pushPending(isBroken)
          is Doc.AtColumn -> {
            val column = maxWidth - remaining
            if (!hasAligned && column > alignedLimit) {
              hasAligned = true
              alignedColumn = column
              alignedEnd.pushPending(isBroken)
            }
            current.doc.pushPending(isBroken)
          }
          is Doc.IfShortLine -> when {
            current.measureExactly &&
                maxWidth - remaining - lineIndent <= current.maxWidth -> current.shortDoc.pushPending(isBroken)
            else -> current.longDoc.pushPending(isBroken)
          }
          is Doc.ShortFirstLine -> when {
            !hasFirstLine -> {
              hasFirstLine = true
              firstLineWidth = current.maxWidth
              firstLineEnd.pushPending(isBroken)
              current.doc.pushPending(false)
            }
            else -> current.doc.pushPending(isBroken)
          }
        }
      }
      return false
    }
  }
}

private const val INITIAL_CAPACITY = 64

private val firstLineEnd: Doc = Doc.Concat(emptyList())

private val alignedEnd: Doc = Doc.Concat(emptyList())
