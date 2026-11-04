package com.siimkinks.kotlinformat

/**
 * Every option changes the output in a fixed way. Options must never make the output depend on the input's existing
 * layout, otherwise formatting stops being canonical.
 */
public data class FormatConfig(
  val maxLineLength: Int = 120,
  val indent: Int = 2,
  val continuationIndent: Int = 4,
  val disabledRules: Set<String> = emptySet()
)
