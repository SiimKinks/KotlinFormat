package com.siimkinks.kotlinformat.syntax

import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.com.intellij.psi.tree.TokenSet
import org.jetbrains.kotlin.lexer.KtModifierKeywordToken
import org.jetbrains.kotlin.lexer.KtTokens

/*
 * The elements of the syntax tree. Names, supertypes and accessors are those of the Kotlin compiler's PSI, which
 * `SyntaxTreeTest` compares them with.
 */

internal open class KtElement(seed: NodeSeed) : SyntaxNode(seed)

internal interface KtModifierListOwner {
  val parent: SyntaxNode?

  val firstChild: SyntaxNode?

  val modifierList: KtModifierList?
    get() {
      var child = firstChild
      while (child != null) {
        if (child is KtModifierList) return child
        child = child.nextSibling
      }
      return null
    }

  val annotationEntries: List<KtAnnotationEntry> get() = modifierList?.annotationEntries.orEmpty()

  fun hasModifier(modifier: KtModifierKeywordToken): Boolean = modifierList?.findChildByType(modifier) != null
}

internal class KtFile(
  seed: NodeSeed,
  val isScript: Boolean
) : KtElement(seed) {
  private val index by lazy(LazyThreadSafetyMode.NONE) {
    ElementIndex(this)
  }

  val importList: KtImportList? get() = child<KtImportList>()

  val importDirectives: List<KtImportDirective> get() = childrenOfType<KtImportList>()
    .flatMap(KtImportList::imports)

  inline fun <reified T : Any> elementsOfType(): List<T> = elementsOfType(T::class.java)

  fun <T : Any> elementsOfType(type: Class<T>): List<T> = index.ofType(type)
}

internal class KtPackageDirective(seed: NodeSeed) : KtElement(seed), KtModifierListOwner

internal class KtFileAnnotationList(seed: NodeSeed) : KtElement(seed)

internal class KtImportList(seed: NodeSeed) : KtElement(seed) {
  val imports: List<KtImportDirective> get() = childrenOfType()
}

internal class KtImportDirective(seed: NodeSeed) : KtElement(seed) {
  val importedReference: KtExpression? get() = child()

  val alias: KtImportAlias? get() = child()

  val isAllUnder: Boolean get() = findChildByType(KtTokens.MUL) != null

  val importedFqName: String? get() = importedReference?.qualifiedName()

  val importedName: String? get() = when {
    isAllUnder -> null
    else -> alias?.name ?: importedReference?.lastName()
  }

  private fun KtExpression.qualifiedName(): String? = when (this) {
    is KtDotQualifiedExpression -> listOfNotNull(
      receiverExpression.qualifiedName(),
      selectorExpression?.qualifiedName()
    )
    .joinToString(".")
    is KtSimpleNameExpression -> referencedName
    else -> null
  }

  private fun KtExpression.lastName(): String? = when (this) {
    is KtDotQualifiedExpression -> selectorExpression?.lastName()
    is KtSimpleNameExpression -> referencedName
    else -> null
  }
}

internal class KtImportAlias(seed: NodeSeed) : KtElement(seed) {
  val nameIdentifier: SyntaxNode? get() = findChildByType(KtTokens.IDENTIFIER)

  val name: String? get() = nameIdentifier?.text
}

internal class KtModifierList(seed: NodeSeed) : KtElement(seed) {
  val annotationEntries: List<KtAnnotationEntry>
    get() {
      val result = ArrayList<KtAnnotationEntry>()
      forEachChild {
        when (it) {
          is KtAnnotationEntry -> result += it
          is KtAnnotation -> result += it.childrenOfType<KtAnnotationEntry>()
        }
      }
      return result
    }
}

internal class KtAnnotation(seed: NodeSeed) : KtElement(seed)

internal class KtAnnotationEntry(seed: NodeSeed) : KtElement(seed) {
  val calleeExpression: KtConstructorCalleeExpression? get() = child()

  val valueArgumentList: KtValueArgumentList? get() = child()

  val shortName: String? get() = calleeExpression
    ?.child<KtTypeReference>()
    ?.typeElement
    ?.let { it as? KtUserType }
    ?.child<KtSimpleNameExpression>()
    ?.referencedName
}

internal class KtAnnotationUseSiteTarget(seed: NodeSeed) : KtElement(seed)

internal class KtContextReceiverList(seed: NodeSeed) : KtElement(seed)

internal class KtContextReceiver(seed: NodeSeed) : KtElement(seed)

internal class KtInitializerList(seed: NodeSeed) : KtElement(seed)

internal class KtSuperTypeList(seed: NodeSeed) : KtElement(seed)

internal open class KtSuperTypeListEntry(seed: NodeSeed) : KtElement(seed)

internal class KtSuperTypeCallEntry(seed: NodeSeed) : KtSuperTypeListEntry(seed) {
  val valueArguments: List<KtValueArgument> get() = child<KtValueArgumentList>()
    ?.arguments
    .orEmpty()
}

internal class KtConstructorDelegationCall(seed: NodeSeed) : KtElement(seed)

internal class KtPropertyDelegate(seed: NodeSeed) : KtElement(seed)

internal class KtClassBody(seed: NodeSeed) : KtElement(seed)

internal class KtParameterList(seed: NodeSeed) : KtElement(seed) {
  val parameters: List<KtParameter> get() = childrenOfType()

  val rightParenthesis: SyntaxNode? get() = findChildByType(KtTokens.RPAR)
}

internal class KtTypeParameterList(seed: NodeSeed) : KtElement(seed) {
  val parameters: List<KtTypeParameter> get() = childrenOfType()
}

internal class KtTypeConstraintList(seed: NodeSeed) : KtElement(seed) {
  val constraints: List<KtTypeConstraint> get() = childrenOfType()
}

internal class KtTypeConstraint(seed: NodeSeed) : KtElement(seed) {
  val subjectTypeParameterName: KtSimpleNameExpression? get() = child()

  val boundTypeReference: KtTypeReference? get() = child()
}

internal class KtTypeArgumentList(seed: NodeSeed) : KtElement(seed) {
  val arguments: List<KtTypeProjection> get() = childrenOfType()
}

internal class KtTypeProjection(seed: NodeSeed) : KtElement(seed), KtModifierListOwner

internal class KtTypeReference(seed: NodeSeed) : KtElement(seed), KtModifierListOwner {
  val typeElement: KtTypeElement? get() = child()
}

internal open class KtTypeElement(seed: NodeSeed) : KtElement(seed)

internal class KtUserType(seed: NodeSeed) : KtTypeElement(seed) {
  val typeArgumentList: KtTypeArgumentList? get() = child()

  val typeArguments: List<KtTypeProjection> get() = typeArgumentList?.arguments.orEmpty()
}

internal class KtFunctionType(seed: NodeSeed) : KtTypeElement(seed) {
  val parameters: List<KtParameter> get() = child<KtParameterList>()
    ?.parameters
    .orEmpty()
}

internal class KtFunctionTypeReceiver(seed: NodeSeed) : KtElement(seed)

internal class KtNullableType(seed: NodeSeed) : KtTypeElement(seed), KtModifierListOwner {
  val innerType: KtTypeElement? get() = child()
}

internal class KtValueArgumentList(seed: NodeSeed) : KtElement(seed) {
  val arguments: List<KtValueArgument> get() = childrenOfType()
}

internal open class KtValueArgument(seed: NodeSeed) : KtElement(seed) {
  val argumentExpression: KtExpression? get() = child()

  val spreadElement: SyntaxNode? get() = findChildByType(KtTokens.MUL)

  val isNamed: Boolean get() = child<KtValueArgumentName>() != null
}

internal class KtLambdaArgument(seed: NodeSeed) : KtValueArgument(seed)

internal class KtValueArgumentName(seed: NodeSeed) : KtElement(seed)

internal open class KtContainerNode(seed: NodeSeed) : KtElement(seed)

internal class KtContainerNodeForControlStructureBody(seed: NodeSeed) : KtContainerNode(seed)

internal class KtCatchClause(seed: NodeSeed) : KtElement(seed) {
  val parameterList: KtParameterList? get() = child()

  val catchBody: KtExpression? get() = child()
}

internal class KtFinallySection(seed: NodeSeed) : KtElement(seed) {
  val finalExpression: KtBlockExpression get() = checkNotNull(child())
}

internal class KtWhenEntry(seed: NodeSeed) : KtElement(seed) {
  val isElse: Boolean get() = findChildByType(KtTokens.ELSE_KEYWORD) != null && guard == null

  val expression: KtExpression? get() = child()

  val conditions: List<KtWhenCondition> get() = childrenOfType()

  val guard: KtWhenEntryGuard? get() = child()
}

internal class KtWhenEntryGuard(seed: NodeSeed) : KtElement(seed) {
  val expression: KtExpression? get() = child()
}

internal open class KtWhenCondition(seed: NodeSeed) : KtElement(seed)

internal class KtWhenConditionInRange(seed: NodeSeed) : KtWhenCondition(seed) {
  val operationReference: KtOperationReferenceExpression get() = checkNotNull(child())

  val rangeExpression: KtExpression? get() = operationReference.nextSiblingOfType()
}

internal class KtWhenConditionIsPattern(seed: NodeSeed) : KtWhenCondition(seed) {
  val isNegated: Boolean get() = findChildByType(KtTokens.NOT_IS) != null

  val typeReference: KtTypeReference? get() = child()
}

internal class KtWhenConditionWithExpression(seed: NodeSeed) : KtWhenCondition(seed) {
  val expression: KtExpression? get() = child()
}

internal open class KtStringTemplateEntry(seed: NodeSeed) : KtElement(seed) {
  val expression: KtExpression? get() = child()
}

internal class KtLiteralStringTemplateEntry(seed: NodeSeed) : KtStringTemplateEntry(seed)

internal class KtBlockStringTemplateEntry(seed: NodeSeed) : KtStringTemplateEntry(seed)

internal open class KtExpression(seed: NodeSeed) : KtElement(seed) {
  protected fun expressionUnder(
    type: IElementType
  ): KtExpression? = findChildByType(type)
    ?.child()
}

internal open class KtDeclaration(seed: NodeSeed) : KtExpression(seed), KtModifierListOwner {
  val containingClassOrObject: KtClassOrObject? get() = when (val parent = parent) {
    is KtClassBody -> parent.parent as? KtClassOrObject
    is KtClassOrObject -> parent
    is KtParameterList -> (parent.parent as? KtPrimaryConstructor)?.containingClassOrObject
    is KtDestructuringDeclaration -> parent.containingClassOrObject.takeIf { this is KtDestructuringDeclarationEntry }
    else -> null
  }

  fun isExpectDeclaration(): Boolean =
      hasModifier(KtTokens.EXPECT_KEYWORD) ||
      containingClassOrObject?.isExpectDeclaration() == true
}

internal interface KtDeclarationWithBody {
  val firstChild: SyntaxNode?

  val bodyExpression: KtExpression?

  val bodyBlockExpression: KtBlockExpression? get() = bodyExpression as? KtBlockExpression
}

internal class KtClassInitializer(seed: NodeSeed) : KtDeclaration(seed)

internal class KtScriptInitializer(seed: NodeSeed) : KtDeclaration(seed) {
  val body: KtExpression? get() = child()
}

internal class KtBackingField(seed: NodeSeed) : KtDeclaration(seed)

internal class KtDestructuringDeclaration(seed: NodeSeed) : KtDeclaration(seed) {
  val entries: List<KtDestructuringDeclarationEntry> get() = childrenOfType()

  val initializer: KtExpression? get() = findChildByType(KtTokens.EQ)
    ?.nextSiblingOfType()
}

internal class KtPropertyAccessor(seed: NodeSeed) : KtDeclaration(seed), KtDeclarationWithBody {
  val isGetter: Boolean get() = findChildByType(KtTokens.GET_KEYWORD) != null

  val isSetter: Boolean get() = findChildByType(KtTokens.SET_KEYWORD) != null

  val namePlaceholder: SyntaxNode
    get() = findChildByType(KtTokens.GET_KEYWORD)
      ?: checkNotNull(findChildByType(KtTokens.SET_KEYWORD))

  val parameterList: KtParameterList? get() = child()

  val parameter: KtParameter? get() = parameterList
    ?.parameters
    ?.firstOrNull()

  val typeReference: KtTypeReference? get() = child()

  val contractDescription: SyntaxNode? get() = findChildByType(KtNodeTypes.CONTRACT_EFFECT_LIST)

  override val bodyExpression: KtExpression? get() = child()

  val property: KtProperty get() = parent as KtProperty

  fun hasBody(): Boolean = bodyExpression != null

  fun hasBlockBody(): Boolean = findChildByType(KtTokens.EQ) == null
}

internal open class KtNamedDeclaration(seed: NodeSeed) : KtDeclaration(seed) {
  open val nameIdentifier: SyntaxNode? get() = findChildByType(KtTokens.IDENTIFIER)

  open val name: String? get() = nameIdentifier
    ?.text
    ?.let(::unquoteIdentifier)
}

internal class KtScript(seed: NodeSeed) : KtNamedDeclaration(seed)

internal class KtTypeParameter(seed: NodeSeed) : KtNamedDeclaration(seed) {
  val extendsBound: KtTypeReference? get() = child()
}

internal open class KtTypeParameterListOwner(seed: NodeSeed) : KtNamedDeclaration(seed) {
  val typeConstraintList: KtTypeConstraintList? get() = child()

  val typeConstraints: List<KtTypeConstraint> get() = typeConstraintList?.constraints.orEmpty()

  val typeParameters: List<KtTypeParameter> get() = child<KtTypeParameterList>()
    ?.parameters
    .orEmpty()
}

internal class KtTypeAlias(seed: NodeSeed) : KtTypeParameterListOwner(seed)

internal open class KtClassOrObject(seed: NodeSeed) : KtTypeParameterListOwner(seed) {
  val body: KtClassBody? get() = child()

  val primaryConstructor: KtPrimaryConstructor? get() = child()

  val secondaryConstructors: List<KtSecondaryConstructor> get() = body
    ?.childrenOfType<KtSecondaryConstructor>()
    .orEmpty()
}

internal open class KtClass(seed: NodeSeed) : KtClassOrObject(seed) {
  val isInterface: Boolean get() = findChildByType(KtTokens.INTERFACE_KEYWORD) != null

  val isEnum: Boolean get() = hasModifier(KtTokens.ENUM_KEYWORD)
}

internal class KtEnumEntry(seed: NodeSeed) : KtClass(seed)

internal class KtObjectDeclaration(seed: NodeSeed) : KtClassOrObject(seed) {
  override val name: String?
    get() = super.name ?: "Companion".takeIf { hasModifier(KtTokens.COMPANION_KEYWORD) && parent !is KtFile }

  val isObjectLiteral: Boolean get() = parent is KtObjectLiteralExpression
}

internal open class KtCallableDeclaration(seed: NodeSeed) : KtTypeParameterListOwner(seed) {
  open val typeReference: KtTypeReference? get() = findChildByType(KtTokens.COLON)
    ?.nextSiblingOfType()

  open val receiverTypeReference: KtTypeReference? get() = null

  open val valueParameterList: KtParameterList? get() = null

  val valueParameters: List<KtParameter> get() = valueParameterList?.parameters.orEmpty()

  protected fun typeReferenceBefore(
    end: TokenSet
  ): KtTypeReference? {
    forEachChild {
      when {
        it.elementType in end -> return null
        it is KtTypeReference -> return it
      }
    }
    return null
  }
}

internal class KtNamedFunction(seed: NodeSeed) : KtCallableDeclaration(seed), KtDeclarationWithBody {
  override val valueParameterList: KtParameterList? get() = child()

  override val receiverTypeReference: KtTypeReference? get() = typeReferenceBefore(receiverEnd)

  override val bodyExpression: KtExpression? get() = child()

  val isLocal: Boolean get() = when (val parent = parent) {
    null,
    is KtFile,
    is KtClassBody -> false
    else -> parent.parent !is KtScript
  }

  fun hasBlockBody(): Boolean = findChildByType(KtTokens.EQ) == null

  private companion object {
    val receiverEnd = TokenSet.create(KtTokens.LPAR, KtTokens.COLON)
  }
}

internal class KtFunctionLiteral(seed: NodeSeed) : KtCallableDeclaration(seed), KtDeclarationWithBody {
  override val nameIdentifier: SyntaxNode? get() = null

  override val name: String get() = "<anonymous>"

  override val typeReference: KtTypeReference? get() = null

  override val valueParameterList: KtParameterList? get() = child()

  override val bodyExpression: KtBlockExpression? get() = child()

  fun hasParameterSpecification(): Boolean = findChildByType(KtTokens.ARROW) != null
}

internal class KtPrimaryConstructor(seed: NodeSeed) : KtCallableDeclaration(seed), KtDeclarationWithBody {
  override val nameIdentifier: SyntaxNode? get() = null

  override val name: String? get() = containingClassOrObject?.name

  override val typeReference: KtTypeReference? get() = null

  override val valueParameterList: KtParameterList? get() = child()

  override val bodyExpression: KtExpression? get() = null

  val constructorKeyword: SyntaxNode? get() = findChildByType(KtTokens.CONSTRUCTOR_KEYWORD)
}

internal class KtSecondaryConstructor(seed: NodeSeed) : KtCallableDeclaration(seed), KtDeclarationWithBody {
  override val nameIdentifier: SyntaxNode? get() = null

  override val name: String? get() = containingClassOrObject?.name

  override val typeReference: KtTypeReference? get() = null

  override val valueParameterList: KtParameterList? get() = child()

  override val bodyExpression: KtExpression? get() = child<KtBlockExpression>()
}

internal class KtProperty(seed: NodeSeed) : KtCallableDeclaration(seed) {
  val isVar: Boolean get() = findChildByType(KtTokens.VAR_KEYWORD) != null

  val isLocal: Boolean get() = parent !is KtFile &&
      containingClassOrObject == null &&
      (parent as? KtBlockExpression)?.parent !is KtScript

  override val receiverTypeReference: KtTypeReference? get() = typeReferenceBefore(receiverEnd)

  val accessors: List<KtPropertyAccessor> get() = childrenOfType()

  val getter: KtPropertyAccessor? get() = accessors.firstOrNull(KtPropertyAccessor::isGetter)

  val fieldDeclaration: KtBackingField? get() = child()

  val initializer: KtExpression? get() = findChildByType(KtTokens.EQ)
    ?.nextSiblingOfType()

  fun hasDelegate(): Boolean = child<KtPropertyDelegate>() != null

  private companion object {
    val receiverEnd = TokenSet.create(KtTokens.COLON)
  }
}

internal class KtDestructuringDeclarationEntry(seed: NodeSeed) : KtCallableDeclaration(seed)

internal class KtParameter(seed: NodeSeed) : KtCallableDeclaration(seed) {
  override val typeReference: KtTypeReference? get() = child()

  val defaultValue: KtExpression? get() = findChildByType(KtTokens.EQ)
    ?.nextSiblingOfType()

  val destructuringDeclaration: KtDestructuringDeclaration? get() = child()

  val isVarArg: Boolean get() = hasModifier(KtTokens.VARARG_KEYWORD)

  fun hasDefaultValue(): Boolean = defaultValue != null

  fun hasValOrVar(): Boolean = findChildByType(KtTokens.VAL_VAR) != null
}

internal class KtBlockExpression(seed: NodeSeed) : KtExpression(seed) {
  val statements: List<KtExpression> get() = childrenOfType()

  val lBrace: SyntaxNode? get() = findChildByType(KtTokens.LBRACE)

  val rBrace: SyntaxNode? get() = findChildByType(KtTokens.RBRACE)
}

internal class KtLambdaExpression(seed: NodeSeed) : KtExpression(seed) {
  val functionLiteral: KtFunctionLiteral get() = checkNotNull(child())

  val bodyExpression: KtBlockExpression? get() = functionLiteral.bodyExpression
}

internal class KtObjectLiteralExpression(seed: NodeSeed) : KtExpression(seed)

internal class KtConstantExpression(seed: NodeSeed) : KtExpression(seed)

internal class KtCollectionLiteralExpression(seed: NodeSeed) : KtExpression(seed)

internal class KtConstructorCalleeExpression(seed: NodeSeed) : KtExpression(seed)

internal class KtConstructorDelegationReferenceExpression(seed: NodeSeed) : KtExpression(seed)

internal class KtThrowExpression(seed: NodeSeed) : KtExpression(seed)

internal class KtStringTemplateExpression(seed: NodeSeed) : KtExpression(seed) {
  val entries: List<KtStringTemplateEntry> get() = childrenOfType()
}

internal class KtAnnotatedExpression(seed: NodeSeed) : KtExpression(seed) {
  val baseExpression: KtExpression? get() = child()
}

internal class KtParenthesizedExpression(seed: NodeSeed) : KtExpression(seed) {
  val expression: KtExpression? get() = child()
}

internal class KtArrayAccessExpression(seed: NodeSeed) : KtExpression(seed) {
  val arrayExpression: KtExpression? get() = child()
}

internal class KtCallExpression(seed: NodeSeed) : KtExpression(seed) {
  val calleeExpression: KtExpression?
    get() = child<KtNameReferenceExpression>() ?: child()

  val valueArgumentList: KtValueArgumentList? get() = child()

  val typeArgumentList: KtTypeArgumentList? get() = child()

  val lambdaArguments: List<KtLambdaArgument> get() = childrenOfType()

  val valueArguments: List<KtValueArgument> get() = valueArgumentList?.arguments.orEmpty() + lambdaArguments
}

internal open class KtQualifiedExpression(seed: NodeSeed) : KtExpression(seed) {
  private val operation get() = findChildByType(KtTokens.OPERATIONS)

  val receiverExpression: KtExpression get() = checkNotNull(operation?.prevSiblingOfType())

  val selectorExpression: KtExpression? get() = operation?.nextSiblingOfType()
}

internal class KtDotQualifiedExpression(seed: NodeSeed) : KtQualifiedExpression(seed)

internal class KtSafeQualifiedExpression(seed: NodeSeed) : KtQualifiedExpression(seed)

internal class KtErrorSafeQualifiedExpression(seed: NodeSeed) : KtQualifiedExpression(seed)

internal open class KtDoubleColonExpression(seed: NodeSeed) : KtExpression(seed)

internal class KtBinaryExpression(seed: NodeSeed) : KtExpression(seed) {
  val operationReference: KtOperationReferenceExpression get() = checkNotNull(child())

  val operationToken: IElementType get() = operationReference.referencedNameElementType

  val left: KtExpression? get() = operationReference.prevSiblingOfType()

  val right: KtExpression? get() = operationReference.nextSiblingOfType()
}

internal class KtBinaryExpressionWithTypeRHS(seed: NodeSeed) : KtExpression(seed) {
  val left: KtExpression get() = checkNotNull(child())
}

internal class KtIsExpression(seed: NodeSeed) : KtExpression(seed) {
  val leftHandSide: KtExpression get() = checkNotNull(child())

  val operationReference: KtOperationReferenceExpression get() = checkNotNull(child())

  val typeReference: KtTypeReference? get() = child()
}

internal open class KtUnaryExpression(seed: NodeSeed) : KtExpression(seed) {
  protected val operationReference: KtOperationReferenceExpression get() = checkNotNull(child())

  open val baseExpression: KtExpression? get() = child()

  val operationToken: IElementType get() = operationReference.referencedNameElementType
}

internal class KtPrefixExpression(seed: NodeSeed) : KtUnaryExpression(seed) {
  override val baseExpression: KtExpression? get() = operationReference.nextSiblingOfType()
}

internal class KtPostfixExpression(seed: NodeSeed) : KtUnaryExpression(seed)

internal open class KtSimpleNameExpression(seed: NodeSeed) : KtExpression(seed) {
  protected open val referencedNameElement: SyntaxNode
    get() = findChildByType(KtTokens.IDENTIFIER) ?: this

  val referencedName: String get() = unquoteIdentifier(referencedNameElement.text)

  val referencedNameElementType: IElementType get() = referencedNameElement.elementType
}

internal class KtNameReferenceExpression(seed: NodeSeed) : KtSimpleNameExpression(seed) {
  override val referencedNameElement: SyntaxNode
    get() = findChildByType(names) ?: this

  private companion object {
    val names = TokenSet.create(
      KtTokens.IDENTIFIER,
      KtTokens.THIS_KEYWORD,
      KtTokens.SUPER_KEYWORD
    )
  }
}

internal class KtLabelReferenceExpression(seed: NodeSeed) : KtSimpleNameExpression(seed)

internal class KtOperationReferenceExpression(seed: NodeSeed) : KtSimpleNameExpression(seed) {
  override val referencedNameElement: SyntaxNode get() = firstChild ?: this
}

internal open class KtExpressionWithLabel(seed: NodeSeed) : KtExpression(seed) {
  val labelQualifier: KtContainerNode? get() = child()

  val targetLabel: KtSimpleNameExpression? get() = labelQualifier?.child()

  val labelName: String? get() = targetLabel?.referencedName
}

internal class KtLabeledExpression(seed: NodeSeed) : KtExpressionWithLabel(seed) {
  val baseExpression: KtExpression? get() = child()
}

internal class KtReturnExpression(seed: NodeSeed) : KtExpressionWithLabel(seed) {
  val returnedExpression: KtExpression? get() = child()
}

internal class KtBreakExpression(seed: NodeSeed) : KtExpressionWithLabel(seed)

internal class KtContinueExpression(seed: NodeSeed) : KtExpressionWithLabel(seed)

internal class KtThisExpression(seed: NodeSeed) : KtExpressionWithLabel(seed)

internal class KtSuperExpression(seed: NodeSeed) : KtExpressionWithLabel(seed)

internal class KtIfExpression(seed: NodeSeed) : KtExpression(seed) {
  val condition: KtExpression? get() = expressionUnder(KtNodeTypes.CONDITION)

  val then: KtExpression? get() = expressionUnder(KtNodeTypes.THEN)

  val `else`: KtExpression? get() = expressionUnder(KtNodeTypes.ELSE)
}

internal class KtTryExpression(seed: NodeSeed) : KtExpression(seed) {
  val tryBlock: KtBlockExpression get() = checkNotNull(child())

  val catchClauses: List<KtCatchClause> get() = childrenOfType()

  val finallyBlock: KtFinallySection? get() = child()
}

internal class KtWhenExpression(seed: NodeSeed) : KtExpression(seed) {
  val entries: List<KtWhenEntry> get() = childrenOfType()

  val subjectVariable: KtProperty? get() = child()

  val subjectExpression: KtExpression? get() = child()

  val elseExpression: KtExpression? get() = entries
    .firstOrNull(KtWhenEntry::isElse)
    ?.expression
}

internal open class KtLoopExpression(seed: NodeSeed) : KtExpression(seed) {
  val body: KtExpression? get() = expressionUnder(KtNodeTypes.BODY)
}

internal class KtForExpression(seed: NodeSeed) : KtLoopExpression(seed) {
  val loopParameter: KtParameter? get() = child()

  val loopRange: KtExpression? get() = expressionUnder(KtNodeTypes.LOOP_RANGE)
}

internal class KtWhileExpression(seed: NodeSeed) : KtLoopExpression(seed) {
  val condition: KtExpression? get() = expressionUnder(KtNodeTypes.CONDITION)
}

internal class KtDoWhileExpression(seed: NodeSeed) : KtLoopExpression(seed) {
  val condition: KtExpression? get() = expressionUnder(KtNodeTypes.CONDITION)
}
