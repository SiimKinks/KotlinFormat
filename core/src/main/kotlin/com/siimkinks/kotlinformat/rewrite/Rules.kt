package com.siimkinks.kotlinformat.rewrite

import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.rewrite.rules.ClarifyingParenthesesRule
import com.siimkinks.kotlinformat.rewrite.rules.EmptyAnnotationParenthesesRule
import com.siimkinks.kotlinformat.rewrite.rules.EmptyCallParenthesesRule
import com.siimkinks.kotlinformat.rewrite.rules.EmptyClassBodyRule
import com.siimkinks.kotlinformat.rewrite.rules.EmptyPrimaryConstructorRule
import com.siimkinks.kotlinformat.rewrite.rules.ExpressionBodyRule
import com.siimkinks.kotlinformat.rewrite.rules.LoopBracesRule
import com.siimkinks.kotlinformat.rewrite.rules.ModifierOrderRule
import com.siimkinks.kotlinformat.rewrite.rules.NegatedOperatorsRule
import com.siimkinks.kotlinformat.rewrite.rules.NullComparisonOrderRule
import com.siimkinks.kotlinformat.rewrite.rules.NumberLiteralCaseRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantAccessorRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantAccessorTypeRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantAnyBoundRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantConstructorKeywordRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantElseBracesRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantParenthesesRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantPublicRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantReturnRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantSemicolonsRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantTemplateBracesRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantTypeRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantUnitRule
import com.siimkinks.kotlinformat.rewrite.rules.RedundantWhenBracesRule
import com.siimkinks.kotlinformat.rewrite.rules.SortImportsRule
import com.siimkinks.kotlinformat.rewrite.rules.UnusedImportsRule

/** Execution order is part of the output contract. Append new rules deliberately. */
internal fun defaultRules(
  config: FormatConfig
): List<Rule> = listOfNotNull(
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
  RedundantReturnRule,
  UnusedImportsRule,
  NegatedOperatorsRule,
  NullComparisonOrderRule,
  RedundantElseBracesRule,
  RedundantParenthesesRule,
  RedundantAccessorTypeRule,
  RedundantAccessorRule,
  RedundantAnyBoundRule,
  EmptyAnnotationParenthesesRule,
  NumberLiteralCaseRule,
  RedundantPublicRule.takeUnless { config.explicitApi }
)
