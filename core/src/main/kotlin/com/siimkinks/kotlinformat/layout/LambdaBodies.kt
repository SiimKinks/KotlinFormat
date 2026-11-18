package com.siimkinks.kotlinformat.layout

import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtLoopExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtThrowExpression
import org.jetbrains.kotlin.psi.KtTryExpression
import org.jetbrains.kotlin.psi.KtUnaryExpression
import org.jetbrains.kotlin.psi.KtWhenExpression

internal fun KtFunctionLiteral.parameterNames(): Set<String> = when {
  hasParameterSpecification() -> valueParameters
    .flatMap { parameter ->
      parameter
        .destructuringDeclaration
        ?.entries
        ?.mapNotNull { it.name }
        ?: listOfNotNull(parameter.name)
    }
    .toSet()
  else -> setOf("it")
}

/**
 * Whether [expression], as the whole body of a lambda with [parameters], does work rather than compute a value from the
 * parameters: it calls something that isn't reached through a parameter, assigns, or is control flow.
 */
internal fun isAction(
  expression: KtExpression?,
  parameters: Set<String>
): Boolean = when (expression) {
  null -> false
  is KtCallExpression -> true
  is KtQualifiedExpression -> {
    var root: KtExpression? = expression
    var calls = false
    while (root is KtQualifiedExpression) {
      if (root.selectorExpression is KtCallExpression) calls = true
      root = root.receiverExpression
    }
    val fromParameter = (root as? KtNameReferenceExpression)?.getReferencedName() in parameters
    !fromParameter && (calls || root is KtCallExpression)
  }
  is KtBinaryExpression -> when (expression.operationToken) {
    in KtTokens.ALL_ASSIGNMENTS -> true
    KtTokens.IDENTIFIER -> isAction(expression.left, parameters)
    else -> isAction(expression.left, parameters) &&
        isAction(expression.right, parameters)
  }
  is KtUnaryExpression -> expression.operationToken == KtTokens.PLUSPLUS ||
      expression.operationToken == KtTokens.MINUSMINUS ||
      isAction(expression.baseExpression, parameters)
  is KtParenthesizedExpression -> isAction(expression.expression, parameters)
  is KtIsExpression -> isAction(expression.leftHandSide, parameters)
  is KtBinaryExpressionWithTypeRHS -> isAction(expression.left, parameters)
  is KtArrayAccessExpression -> isAction(expression.arrayExpression, parameters)
  is KtIfExpression,
  is KtWhenExpression,
  is KtTryExpression,
  is KtReturnExpression,
  is KtThrowExpression,
  is KtLoopExpression -> true
  else -> false
}
