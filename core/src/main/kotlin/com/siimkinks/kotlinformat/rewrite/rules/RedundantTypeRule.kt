package com.siimkinks.kotlinformat.rewrite.rules

import com.siimkinks.kotlinformat.TypeInference
import com.siimkinks.kotlinformat.collapseWhitespace
import com.siimkinks.kotlinformat.parse.elementsOfType
import com.siimkinks.kotlinformat.rewrite.Rule
import com.siimkinks.kotlinformat.rewrite.TextEdit
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtUserType
import java.math.BigInteger

/**
 * Removes a declared type that the declaration's expression infers to anyway: the expression body of a function, the
 * initializer of a property, or the expression-body getter of a `val` without an initializer. [typeInference] sets
 * which expressions count. With [explicitApi], public and protected declarations keep their types. Delegated properties
 * and explicit backing fields always keep theirs.
 */
internal class RedundantTypeRule(
  private val typeInference: TypeInference,
  private val explicitApi: Boolean
) : Rule {
  override val id = "redundantType"

  override fun edits(file: KtFile): List<TextEdit> {
    val shadowed = lazy(LazyThreadSafetyMode.NONE) {
      shadowedNames(file)
    }
    return file
      .elementsOfType<KtCallableDeclaration>()
      .flatMap {
        edits(
          declaration = it,
          shadowed = shadowed
        )
      }
  }

  private fun edits(
    declaration: KtCallableDeclaration,
    shadowed: Lazy<Set<String>?>
  ): List<TextEdit> {
    val typeReference = declaration.typeReference ?: return emptyList()
    val expression = typedExpression(declaration)
      ?: return emptyList()
    if (
      explicitApi &&
      !declaration.isLocal() &&
      !declaration.isNonPublic()
    ) {
      return emptyList()
    }
    val colon = declaration
      .node
      .findChildByType(KtTokens.COLON)
      ?: return emptyList()
    val removeType = TextEdit(
      start = colon.startOffset,
      end = typeReference.textRange.endOffset,
      replacement = ""
    )
    val declaredType = typeReference.text.collapseWhitespace()
    return when {
      declaredType == literalType(expression) -> listOf(removeType)
      typeInference >= TypeInference.NAMED_CALLS -> namedCall(
        typeReference = typeReference,
        expression = expression,
        shadowed = shadowed,
        trustExpressions = typeInference >= TypeInference.EXPRESSIONS &&
            (declaration as? KtProperty)?.isVar != true
      )
      ?.let {
        listOfNotNull(removeType, it.typeArguments)
      }
      ?: expressionEdits(declaration, expression, removeType)
      else -> expressionEdits(declaration, expression, removeType)
    }
  }

  private fun expressionEdits(
    declaration: KtCallableDeclaration,
    expression: KtExpression,
    removeType: TextEdit
  ): List<TextEdit> = when {
    typeInference >= TypeInference.EXPRESSIONS &&
        infersFromItself(declaration, expression) -> listOf(removeType)
    else -> emptyList()
  }

  private class NamedCall(val typeArguments: TextEdit?)

  /**
   * A constructor call of exactly the declared type, or a Kotlin collection factory returning it. Declared type
   * arguments missing from the call are moved onto it, unless the factory's arguments infer exactly those types.
   */
  private fun namedCall(
    typeReference: KtTypeReference,
    expression: KtExpression,
    shadowed: Lazy<Set<String>?>,
    trustExpressions: Boolean
  ): NamedCall? {
    val type = typeReference.typeElement as? KtUserType ?: return null
    val call = when (expression) {
      is KtDotQualifiedExpression -> expression.selectorExpression as? KtCallExpression
      else -> expression
    } as? KtCallExpression
      ?: return null
    val callee = call.calleeExpression as? KtNameReferenceExpression ?: return null
    val name = callee.getReferencedName()
    if (name in (shadowed.value ?: return null)) return null
    val calledPath = when (expression) {
      is KtDotQualifiedExpression -> "${expression.receiverExpression.text}.$name"
      else -> name
    }
    .collapseWhitespace()
    val typePath = type
      .text
      .substringBefore('<')
      .collapseWhitespace()
    val isFactory = expression !is KtDotQualifiedExpression &&
        collectionFactories[name] == typePath
    if (calledPath != typePath && !isFactory) return null
    val declaredArguments = type
      .typeArgumentList
      ?.text
      ?.collapseWhitespace()
    val callArguments = call
      .typeArgumentList
      ?.text
      ?.collapseWhitespace()
    val elementsInferExactly = isFactory &&
        callArguments == null &&
        argumentsInfer(
          call = call,
          elementTypes = type.typeArguments.map { it.text.collapseWhitespace() },
          trustExpressions = trustExpressions
        )
    return when {
      callArguments == declaredArguments || elementsInferExactly -> NamedCall(typeArguments = null)
      callArguments == null && declaredArguments != null -> NamedCall(
        typeArguments = TextEdit(
          start = callee.textRange.endOffset,
          end = callee.textRange.endOffset,
          replacement = declaredArguments
        )
      )
      else -> null
    }
  }

  /**
   * Names a call in this file might not mean what it says: functions declared or explicitly imported here, and classes
   * with an `invoke` operator. Null when the file has `*` imports, which could bring in any name.
   */
  private fun shadowedNames(file: KtFile): Set<String>? {
    val imports = file.importDirectives
    if (imports.any(KtImportDirective::isAllUnder)) return null
    val functions = file.elementsOfType<KtNamedFunction>()
    val declaredFunctions = functions.mapNotNull(KtNamedFunction::getName)
    val invokable = functions
      .filter { it.name == "invoke" && it.hasModifier(KtTokens.OPERATOR_KEYWORD) }
      .mapNotNull {
        PsiTreeUtil
          .getParentOfType(it, KtClass::class.java)
          ?.name
      }
    val importedFunctions = imports
      .filterNot { it.importedFqName?.asString() == "kotlin.collections.${it.importedName}" }
      .filter { it.importedName?.asString() in collectionFactories }
      .mapNotNull { it.importedName?.asString() }
    return (declaredFunctions + invokable + importedFunctions).toSet()
  }

  private fun typedExpression(
    declaration: KtCallableDeclaration
  ): KtExpression? = when (declaration) {
    is KtNamedFunction -> declaration.bodyExpression?.takeUnless {
      declaration.hasBlockBody()
    }
    is KtProperty -> when {
      declaration.hasDelegate() || declaration.fieldDeclaration != null -> null
      declaration.getter?.typeReference != null -> null
      declaration.initializer != null -> declaration.initializer
      declaration.isVar -> null
      else -> declaration
        .getter
        ?.takeIf { it.hasBody() && !it.hasBlockBody() }
        ?.bodyExpression
    }
    else -> null
  }

  private fun KtCallableDeclaration.isLocal() =
      (this as? KtNamedFunction)?.isLocal == true ||
      (this as? KtProperty)?.isLocal == true

  private fun KtCallableDeclaration.isNonPublic() =
      hasModifier(KtTokens.PRIVATE_KEYWORD) ||
      hasModifier(KtTokens.INTERNAL_KEYWORD)

  /**
   * Whether [expression]'s type is determined without the declared type. Calls, chains and references qualify; anything
   * whose type may depend on the expected type, could widen to a supertype, or refers back to the declaration does not.
   */
  private fun infersFromItself(
    declaration: KtCallableDeclaration,
    expression: KtExpression
  ): Boolean {
    if (
      (declaration as? KtProperty)?.isVar == true ||
      declaration.typeReference?.typeElement is KtNullableType
    ) {
      return false
    }
    val name = declaration.name
    val refersToItself = PsiTreeUtil
      .collectElementsOfType(
        expression,
        KtNameReferenceExpression::class.java
      )
      .any { it.getReferencedName() == name }
    return !refersToItself && isSelfTyped(expression)
  }

  /** Calls with arguments, chains ending in one, and references: expressions not typed by what they are assigned to. */
  private fun isSelfTyped(expression: KtExpression): Boolean {
    val last = when (expression) {
      is KtDotQualifiedExpression -> expression.selectorExpression
      else -> expression
    }
    return when (last) {
      is KtCallExpression -> last.valueArguments.isNotEmpty() || last.typeArgumentList != null
      is KtNameReferenceExpression,
      is KtThisExpression,
      is KtArrayAccessExpression -> true
      else -> false
    }
  }

  /**
   * Whether a collection factory's arguments infer exactly [elementTypes]: literals of exactly those types, `to` pairs
   * of them for maps, or with [trustExpressions] also self-typed expressions for non-nullable element types.
   */
  private fun argumentsInfer(
    call: KtCallExpression,
    elementTypes: List<String>,
    trustExpressions: Boolean
  ): Boolean {
    val arguments = call.valueArguments
    if (arguments.isEmpty() || call.lambdaArguments.isNotEmpty()) {
      return false
    }
    if (arguments.any { it.getSpreadElement() != null || it.isNamed() }) {
      return false
    }
    fun infers(expression: KtExpression?, type: String) =
        expression != null &&
        (
          literalType(expression) == type ||
          (
            trustExpressions &&
            !type.endsWith("?") &&
            isSelfTyped(expression)
          )
        )
    return arguments.all { argument ->
      val expression = argument.getArgumentExpression()
      when (elementTypes.size) {
        1 -> infers(expression, elementTypes[0])
        2 -> (expression as? KtBinaryExpression)
          ?.takeIf { it.operationReference.getReferencedName() == "to" }
          ?.let {
            infers(it.left, elementTypes[0]) &&
                infers(it.right, elementTypes[1])
          } == true
        else -> false
      }
    }
  }

  private fun literalType(
    expression: KtExpression
  ): String? = when (expression) {
    is KtStringTemplateExpression -> "String"
    is KtPrefixExpression -> expression
      .baseExpression
      ?.takeIf { expression.operationToken == KtTokens.MINUS }
      ?.let {
        (it as? KtConstantExpression)?.let(::numberType)
      }
    is KtConstantExpression -> when (expression.node.elementType) {
      KtNodeTypes.BOOLEAN_CONSTANT -> "Boolean"
      KtNodeTypes.CHARACTER_CONSTANT -> "Char"
      else -> numberType(expression)
    }
    else -> null
  }

  private fun numberType(constant: KtConstantExpression): String? {
    val text = constant.text.replace("_", "")
    return when (constant.node.elementType) {
      KtNodeTypes.FLOAT_CONSTANT -> when {
        text.endsWith('f') || text.endsWith('F') -> "Float"
        else -> "Double"
      }
      KtNodeTypes.INTEGER_CONSTANT -> integerType(text)
      else -> null
    }
  }

  private fun integerType(text: String): String? {
    val (prefix, digits, suffix) = integerLiteral
      .matchEntire(text)
      ?.destructured
      ?: return null
    val radix = when (prefix.lowercase()) {
      "0x" -> 16
      "0b" -> 2
      else -> 10
    }
    val value = digits
      .toBigIntegerOrNull(radix)
      ?: return null
    return when (suffix) {
      "L" -> "Long".takeIf { value <= BigInteger.valueOf(Long.MAX_VALUE) }
      "" -> "Int".takeIf { value <= BigInteger.valueOf(Int.MAX_VALUE.toLong()) }
      else -> null
    }
  }

  private companion object {
    val integerLiteral = Regex("(0[xXbB])?([0-9a-fA-F]+)(L|[uU]L?)?")

    val collectionFactories = mapOf(
      "emptyList" to "List",
      "listOf" to "List",
      "mutableListOf" to "MutableList",
      "arrayListOf" to "ArrayList",
      "emptySet" to "Set",
      "setOf" to "Set",
      "mutableSetOf" to "MutableSet",
      "hashSetOf" to "HashSet",
      "linkedSetOf" to "LinkedHashSet",
      "emptyMap" to "Map",
      "mapOf" to "Map",
      "mutableMapOf" to "MutableMap",
      "hashMapOf" to "HashMap",
      "linkedMapOf" to "LinkedHashMap",
      "emptySequence" to "Sequence",
      "sequenceOf" to "Sequence",
      "emptyArray" to "Array",
      "arrayOf" to "Array"
    )
  }
}
