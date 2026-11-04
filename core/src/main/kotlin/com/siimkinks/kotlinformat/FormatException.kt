package com.siimkinks.kotlinformat

public sealed class FormatException(message: String) : RuntimeException(message) {
  public class SyntaxError(
    public val line: Int,
    public val column: Int,
    public val description: String
  ) : FormatException("$line:$column: $description")

  /** The formatted output does not parse to the same tree as the input. This is always a formatter bug. */
  public class NonEquivalentOutput(detail: String) : FormatException("Formatter changed program structure: $detail")
}
