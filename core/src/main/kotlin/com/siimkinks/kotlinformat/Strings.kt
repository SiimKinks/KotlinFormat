package com.siimkinks.kotlinformat

private val whitespace = Regex("\\s+")

internal fun String.lineAt(offset: Int) = substring(0, offset)
  .count { it == '\n' } + 1

internal fun String.columnAt(offset: Int) = offset - lastIndexOf('\n', startIndex = offset - 1)

internal fun String.collapseWhitespace() = when {
  any { it in '\t' .. '\r' } || "  " in this -> replace(whitespace, " ")
  else -> this
}
