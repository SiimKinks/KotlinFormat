package com.siimkinks.kotlinformat.rewrite

internal data class TextEdit(
  val start: Int,
  val end: Int,
  val replacement: String
) {
  init {
    require(start in 0 .. end) { "Invalid edit range $start..$end" }
  }
}

internal fun String.applyEdits(edits: List<TextEdit>): String {
  if (edits.isEmpty()) return this
  val sorted = edits.sortedWith(compareBy(TextEdit::start, TextEdit::end))
  sorted
    .zipWithNext()
    .forEach { (previous, next) ->
      require(previous.end <= next.start) { "Overlapping edits $previous and $next" }
    }
  return buildString {
    var position = 0
    for ((start, end, replacement) in sorted) {
      append(this@applyEdits, position, start)
      append(replacement)
      position = end
    }
    append(this@applyEdits, position, this@applyEdits.length)
  }
}
