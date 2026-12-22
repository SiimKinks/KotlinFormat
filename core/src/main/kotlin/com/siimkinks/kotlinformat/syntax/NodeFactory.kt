package com.siimkinks.kotlinformat.syntax

import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.TokenType
import org.jetbrains.kotlin.com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.lexer.KtTokens

internal object NodeFactory {
  private val elements = table(
    KtNodeTypes.CLASS to ::KtClass,
    KtNodeTypes.FUN to ::KtNamedFunction,
    KtNodeTypes.PROPERTY to ::KtProperty,
    KtNodeTypes.DESTRUCTURING_DECLARATION to ::KtDestructuringDeclaration,
    KtNodeTypes.DESTRUCTURING_DECLARATION_ENTRY to ::KtDestructuringDeclarationEntry,
    KtNodeTypes.OBJECT_DECLARATION to ::KtObjectDeclaration,
    KtNodeTypes.TYPEALIAS to ::KtTypeAlias,
    KtNodeTypes.ENUM_ENTRY to ::KtEnumEntry,
    KtNodeTypes.CLASS_INITIALIZER to ::KtClassInitializer,
    KtNodeTypes.SCRIPT_INITIALIZER to ::KtScriptInitializer,
    KtNodeTypes.SECONDARY_CONSTRUCTOR to ::KtSecondaryConstructor,
    KtNodeTypes.PRIMARY_CONSTRUCTOR to ::KtPrimaryConstructor,
    KtNodeTypes.CONTEXT_RECEIVER to ::KtContextReceiver,
    KtNodeTypes.CONTEXT_PARAMETER_LIST to ::KtContextReceiverList,
    KtNodeTypes.TYPE_PARAMETER_LIST to ::KtTypeParameterList,
    KtNodeTypes.TYPE_PARAMETER to ::KtTypeParameter,
    KtNodeTypes.SUPER_TYPE_LIST to ::KtSuperTypeList,
    KtNodeTypes.DELEGATED_SUPER_TYPE_ENTRY to ::KtSuperTypeListEntry,
    KtNodeTypes.SUPER_TYPE_CALL_ENTRY to ::KtSuperTypeCallEntry,
    KtNodeTypes.SUPER_TYPE_ENTRY to ::KtSuperTypeListEntry,
    KtNodeTypes.PROPERTY_DELEGATE to ::KtPropertyDelegate,
    KtNodeTypes.CONSTRUCTOR_CALLEE to ::KtConstructorCalleeExpression,
    KtNodeTypes.VALUE_PARAMETER_LIST to ::KtParameterList,
    KtNodeTypes.VALUE_PARAMETER to ::KtParameter,
    KtNodeTypes.CLASS_BODY to ::KtClassBody,
    KtNodeTypes.IMPORT_LIST to ::KtImportList,
    KtNodeTypes.FILE_ANNOTATION_LIST to ::KtFileAnnotationList,
    KtNodeTypes.IMPORT_DIRECTIVE to ::KtImportDirective,
    KtNodeTypes.IMPORT_ALIAS to ::KtImportAlias,
    KtNodeTypes.MODIFIER_LIST to ::KtModifierList,
    KtNodeTypes.ANNOTATION to ::KtAnnotation,
    KtNodeTypes.ANNOTATION_ENTRY to ::KtAnnotationEntry,
    KtNodeTypes.ANNOTATION_TARGET to ::KtAnnotationUseSiteTarget,
    KtNodeTypes.TYPE_ARGUMENT_LIST to ::KtTypeArgumentList,
    KtNodeTypes.VALUE_ARGUMENT_LIST to ::KtValueArgumentList,
    KtNodeTypes.VALUE_ARGUMENT to ::KtValueArgument,
    KtNodeTypes.LAMBDA_ARGUMENT to ::KtLambdaArgument,
    KtNodeTypes.VALUE_ARGUMENT_NAME to ::KtValueArgumentName,
    KtNodeTypes.TYPE_REFERENCE to ::KtTypeReference,
    KtNodeTypes.USER_TYPE to ::KtUserType,
    KtNodeTypes.DYNAMIC_TYPE to ::KtTypeElement,
    KtNodeTypes.FUNCTION_TYPE to ::KtFunctionType,
    KtNodeTypes.FUNCTION_TYPE_RECEIVER to ::KtFunctionTypeReceiver,
    KtNodeTypes.NULLABLE_TYPE to ::KtNullableType,
    KtNodeTypes.INTERSECTION_TYPE to ::KtTypeElement,
    KtNodeTypes.UNION_TYPE to ::KtTypeElement,
    KtNodeTypes.TYPE_PROJECTION to ::KtTypeProjection,
    KtNodeTypes.PROPERTY_ACCESSOR to ::KtPropertyAccessor,
    KtNodeTypes.BACKING_FIELD to ::KtBackingField,
    KtNodeTypes.INITIALIZER_LIST to ::KtInitializerList,
    KtNodeTypes.TYPE_CONSTRAINT_LIST to ::KtTypeConstraintList,
    KtNodeTypes.TYPE_CONSTRAINT to ::KtTypeConstraint,
    KtNodeTypes.CONSTRUCTOR_DELEGATION_CALL to ::KtConstructorDelegationCall,
    KtNodeTypes.CONSTRUCTOR_DELEGATION_REFERENCE to ::KtConstructorDelegationReferenceExpression,
    KtNodeTypes.NULL to ::KtConstantExpression,
    KtNodeTypes.BOOLEAN_CONSTANT to ::KtConstantExpression,
    KtNodeTypes.FLOAT_CONSTANT to ::KtConstantExpression,
    KtNodeTypes.CHARACTER_CONSTANT to ::KtConstantExpression,
    KtNodeTypes.INTEGER_CONSTANT to ::KtConstantExpression,
    KtNodeTypes.STRING_TEMPLATE to ::KtStringTemplateExpression,
    KtNodeTypes.LONG_STRING_TEMPLATE_ENTRY to ::KtBlockStringTemplateEntry,
    KtNodeTypes.SHORT_STRING_TEMPLATE_ENTRY to ::KtStringTemplateEntry,
    KtNodeTypes.LITERAL_STRING_TEMPLATE_ENTRY to ::KtLiteralStringTemplateEntry,
    KtNodeTypes.ESCAPE_STRING_TEMPLATE_ENTRY to ::KtStringTemplateEntry,
    KtNodeTypes.PARENTHESIZED to ::KtParenthesizedExpression,
    KtNodeTypes.RETURN to ::KtReturnExpression,
    KtNodeTypes.THROW to ::KtThrowExpression,
    KtNodeTypes.CONTINUE to ::KtContinueExpression,
    KtNodeTypes.BREAK to ::KtBreakExpression,
    KtNodeTypes.IF to ::KtIfExpression,
    KtNodeTypes.CONDITION to ::KtContainerNode,
    KtNodeTypes.THEN to ::KtContainerNodeForControlStructureBody,
    KtNodeTypes.ELSE to ::KtContainerNodeForControlStructureBody,
    KtNodeTypes.TRY to ::KtTryExpression,
    KtNodeTypes.CATCH to ::KtCatchClause,
    KtNodeTypes.FINALLY to ::KtFinallySection,
    KtNodeTypes.FOR to ::KtForExpression,
    KtNodeTypes.WHILE to ::KtWhileExpression,
    KtNodeTypes.DO_WHILE to ::KtDoWhileExpression,
    KtNodeTypes.LOOP_RANGE to ::KtContainerNode,
    KtNodeTypes.BODY to ::KtContainerNodeForControlStructureBody,
    KtNodeTypes.BLOCK to ::KtBlockExpression,
    KtNodeTypes.LAMBDA_EXPRESSION to ::KtLambdaExpression,
    KtNodeTypes.FUNCTION_LITERAL to ::KtFunctionLiteral,
    KtNodeTypes.ANNOTATED_EXPRESSION to ::KtAnnotatedExpression,
    KtNodeTypes.REFERENCE_EXPRESSION to ::KtNameReferenceExpression,
    KtNodeTypes.ENUM_ENTRY_SUPERCLASS_REFERENCE_EXPRESSION to ::KtSimpleNameExpression,
    KtNodeTypes.OPERATION_REFERENCE to ::KtOperationReferenceExpression,
    KtNodeTypes.LABEL to ::KtLabelReferenceExpression,
    KtNodeTypes.LABEL_QUALIFIER to ::KtContainerNode,
    KtNodeTypes.THIS_EXPRESSION to ::KtThisExpression,
    KtNodeTypes.SUPER_EXPRESSION to ::KtSuperExpression,
    KtNodeTypes.BINARY_EXPRESSION to ::KtBinaryExpression,
    KtNodeTypes.BINARY_WITH_TYPE to ::KtBinaryExpressionWithTypeRHS,
    KtNodeTypes.IS_EXPRESSION to ::KtIsExpression,
    KtNodeTypes.PREFIX_EXPRESSION to ::KtPrefixExpression,
    KtNodeTypes.POSTFIX_EXPRESSION to ::KtPostfixExpression,
    KtNodeTypes.LABELED_EXPRESSION to ::KtLabeledExpression,
    KtNodeTypes.CALL_EXPRESSION to ::KtCallExpression,
    KtNodeTypes.ARRAY_ACCESS_EXPRESSION to ::KtArrayAccessExpression,
    KtNodeTypes.INDICES to ::KtContainerNode,
    KtNodeTypes.DOT_QUALIFIED_EXPRESSION to ::KtDotQualifiedExpression,
    KtNodeTypes.CALLABLE_REFERENCE_EXPRESSION to ::KtDoubleColonExpression,
    KtNodeTypes.CLASS_LITERAL_EXPRESSION to ::KtDoubleColonExpression,
    KtNodeTypes.SAFE_ACCESS_EXPRESSION to ::KtSafeQualifiedExpression,
    KtNodeTypes.ERROR_SAFE_ACCESS_EXPRESSION to ::KtErrorSafeQualifiedExpression,
    KtNodeTypes.OBJECT_LITERAL to ::KtObjectLiteralExpression,
    KtNodeTypes.WHEN to ::KtWhenExpression,
    KtNodeTypes.WHEN_ENTRY to ::KtWhenEntry,
    KtNodeTypes.WHEN_ENTRY_GUARD to ::KtWhenEntryGuard,
    KtNodeTypes.WHEN_CONDITION_IN_RANGE to ::KtWhenConditionInRange,
    KtNodeTypes.WHEN_CONDITION_IS_PATTERN to ::KtWhenConditionIsPattern,
    KtNodeTypes.WHEN_CONDITION_EXPRESSION to ::KtWhenConditionWithExpression,
    KtNodeTypes.COLLECTION_LITERAL_EXPRESSION to ::KtCollectionLiteralExpression,
    KtNodeTypes.PACKAGE_DIRECTIVE to ::KtPackageDirective,
    KtNodeTypes.SCRIPT to ::KtScript
  )

  private val leaves = table(
    TokenType.WHITE_SPACE to ::WhiteSpace,
    KtTokens.EOL_COMMENT to ::Comment,
    KtTokens.BLOCK_COMMENT to ::Comment,
    KtTokens.SHEBANG_COMMENT to ::Comment,
    KtTokens.DOC_COMMENT to ::KDoc
  )

  fun element(seed: NodeSeed): SyntaxNode = elements
    .getOrNull(
      seed.type
        .index
        .toInt()
    )
    ?.invoke(seed)
    ?: KtElement(seed)

  fun leaf(seed: NodeSeed): SyntaxNode = leaves
    .getOrNull(
      seed.type
        .index
        .toInt()
    )
    ?.invoke(seed)
    ?: SyntaxNode(seed)

  private fun table(
    vararg entries: Pair<IElementType, (NodeSeed) -> SyntaxNode>
  ): Array<((NodeSeed) -> SyntaxNode)?> {
    val table = arrayOfNulls<(NodeSeed) -> SyntaxNode>(entries.maxOf { it.first.index } + 1)
    for ((type, create) in entries) {
      table[type.index.toInt()] = create
    }
    return table
  }
}
