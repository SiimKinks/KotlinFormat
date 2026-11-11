package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.rewrite.rules.ClarifyingParenthesesRule
import com.siimkinks.kotlinformat.rewrite.rules.EmptyCallParenthesesRule
import com.siimkinks.kotlinformat.rewrite.rules.EmptyClassBodyRule
import com.siimkinks.kotlinformat.rewrite.rules.EmptyPrimaryConstructorRule
import com.siimkinks.kotlinformat.rewrite.rules.ExpressionBodyRule
import com.siimkinks.kotlinformat.rewrite.rules.LoopBracesRule
import com.siimkinks.kotlinformat.rewrite.rules.ModifierOrderRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantConstructorKeywordRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantReturnRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantSemicolonsRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantTypeRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantTemplateBracesRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantUnitRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantWhenBracesRule
import com.siimkinks.kotlinformat.rewrite.rules.SortImportsRule

/** Execution order is part of the output contract. Append new rules deliberately. */
internal fun defaultRules(config: FormatConfig): List<Rule> = listOf(
  RedundantSemicolonsRule,
  ExpressionBodyRule,
  RedundantTypeRule(
    typeInference = config.typeInference,
    explicitApi = config.explicitApi
  ),
  EmptyClassBodyRule,
  SortImportsRule,
  ClarifyingParenthesesRule,
  RedundantWhenBracesRule,
  LoopBracesRule,
  RedundantTemplateBracesRule,
  ModifierOrderRule,
  RedundantUnitRule,
  EmptyCallParenthesesRule,
  RedundantConstructorKeywordRule,
  EmptyPrimaryConstructorRule,
  RedundantReturnRule
)
