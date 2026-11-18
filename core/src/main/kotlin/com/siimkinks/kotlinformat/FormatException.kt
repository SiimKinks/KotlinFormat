package com.siimkinks.kotlinformat

public sealed class FormatException(message: String) : RuntimeException(message) {
  /** The input does not parse. [line] and [column] are 1-based positions in the input. */
  public class SyntaxError(
    public val line: Int,
    public val column: Int,
    public val description: String
  ) : FormatException("$line:$column: $description")

  /**
   * The formatted output does not parse, so nothing is written. This is always a formatter bug, not a problem with the
   * input. [line] and [column] are 1-based positions in the formatted output and [outputLine] is that line's text.
   */
  public class InvalidOutput(
    public val line: Int,
    public val column: Int,
    public val description: String,
    public val outputLine: String
  ) : FormatException(
    "Formatter produced invalid output for this file (internal formatter error, file left unchanged): " +
        "$description at line $line, column $column of the formatted output: ${outputLine.trim()}"
  )

  /**
   * The rewrite rule [ruleId] produced code that does not parse, removed or changed a comment, or kept making edits
   * pass after pass, so nothing is written. This is always a formatter bug, not a problem with the input. [line] and
   * [column] are 1-based positions in the input where the rule's failing edit is, and [inputLine] is that line's text.
   */
  public class RuleFailure(
    public val ruleId: String,
    public val line: Int,
    public val column: Int,
    public val description: String,
    public val inputLine: String
  ) : FormatException(
    "Rewrite rule '$ruleId' failed for this file (internal formatter error, file left unchanged): " +
        "$description at line $line, column $column of the input: ${inputLine.trim()}"
  )

  /** The formatted output does not parse to the same tree as the input. This is always a formatter bug. */
  public class NonEquivalentOutput(detail: String) : FormatException("Formatter changed program structure: $detail")
}
