package com.siimkinks.kotlinformat.layout

import com.siimkinks.kotlinformat.syntax.KtArrayAccessExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpression
import com.siimkinks.kotlinformat.syntax.KtBinaryExpressionWithTypeRHS
import com.siimkinks.kotlinformat.syntax.KtCallExpression
import com.siimkinks.kotlinformat.syntax.KtExpression
import com.siimkinks.kotlinformat.syntax.KtFunctionLiteral
import com.siimkinks.kotlinformat.syntax.KtIfExpression
import com.siimkinks.kotlinformat.syntax.KtIsExpression
import com.siimkinks.kotlinformat.syntax.KtLoopExpression
import com.siimkinks.kotlinformat.syntax.KtNameReferenceExpression
import com.siimkinks.kotlinformat.syntax.KtParenthesizedExpression
import com.siimkinks.kotlinformat.syntax.KtQualifiedExpression
import com.siimkinks.kotlinformat.syntax.KtReturnExpression
import com.siimkinks.kotlinformat.syntax.KtThrowExpression
import com.siimkinks.kotlinformat.syntax.KtTryExpression
import com.siimkinks.kotlinformat.syntax.KtUnaryExpression
import com.siimkinks.kotlinformat.syntax.KtWhenExpression
import org.jetbrains.kotlin.lexer.KtTokens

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
    val fromParameter = (root as? KtNameReferenceExpression)?.referencedName in parameters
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
