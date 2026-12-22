package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.syntax.KtFile

/**
 * A meaning-preserving rewrite. Rules see only the syntax tree and must not depend on the input's whitespace: the
 * layout stage rebuilds whitespace afterwards. Running a rule on its own output must produce no edits.
 */
internal interface Rule {
  /** Stable name used in configuration to disable the rule. */
  val id: String

  fun edits(file: KtFile): List<TextEdit>
}
