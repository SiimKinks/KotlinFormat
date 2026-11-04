package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.rewrite.rules.SortImportsRule

/** Execution order is part of the output contract. Append new rules deliberately. */
internal val defaultRules: List<Rule> = listOf(
  SortImportsRule
)
