package com.siimkinks.kotlinformat

/**
 * Every option changes the output in a fixed way. Options must never make the output depend on the input's existing
 * layout, otherwise formatting stops being canonical.
 */
public data class FormatConfig(
  val maxLineLength: Int = 120,
  val indent: Int = 2,
  val continuationIndent: Int = 4,
  /** Puts every argument of a call with more than one named argument on its own line. */
  val namedArgumentsOnSeparateLines: Boolean = true,
  /**
   * Ends parameter and argument lists that are broken across lines with a trailing comma. Lists on one line never have
   * one. The input's trailing commas are ignored either way, so they never decide whether a list breaks.
   */
  val trailingCommas: Boolean = false,
  /** Writes `..` and `..<` with a space on each side, as in `0 .. 9`. Without it, ranges are tight: `0..9`. */
  val spaceAroundRanges: Boolean = true,
  /** Which expressions `redundantType` may remove a declared type for. */
  val typeInference: TypeInference = TypeInference.NAMED_CALLS,
  /**
   * Keeps the declared types of public and protected declarations and the `public` modifier, which explicit API mode
   * requires. Turn off for code that doesn't use explicit API mode, such as applications, to let `redundantType` change
   * those types too and `redundantPublic` remove `public` where it is the default.
   */
  val explicitApi: Boolean = true,
  val disabledRules: Set<String> = emptySet()
)
