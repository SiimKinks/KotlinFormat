package com.siimkinks.kotlinformat.syntax

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.parse.CompilerParser
import com.siimkinks.kotlinformat.parse.KotlinParser
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.com.intellij.lang.ASTNode
import org.jetbrains.kotlin.com.intellij.psi.PsiComment
import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.junit.jupiter.api.Test
import java.io.File
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/** Compares the syntax tree with the compiler's own: the nodes, and for elements the supertypes and all accessors. */
class SyntaxTreeTest {
  @Test
  fun `the tree and its accessors match the compiler's PSI`() {
    val fixtures = File("src/test/resources/fixtures")
      .walkTopDown()
      .filter { it.name.endsWith(".kt") || it.name.endsWith(".kts") }
      .sortedBy(File::getPath)
      .toList()

    val differences = fixtures.flatMap { file ->
      differences(
        source = file.readText(),
        isScript = file.extension == "kts"
      )
      .map { "${file.name}: $it" }
    }

    assertThat(differences)
      .isEmpty()
  }

  @Test
  fun `comments and whitespace attach to the same nodes as in the compiler's PSI`() {
    val sources = listOf(
      "",
      "\n\n",
      "// only a comment",
      "#!/usr/bin/env kotlin\n\nval a = 1\n",
      "/** a */\n\n// b\n\n/* c */ // d\nclass A // e\n// f\n",
      "package a // b\n\n// c\nimport d // e\n// f\n\nval g = 1",
      "class A {\n  // a\n\n  // b\n  constructor() // c\n  : this(1) // d\n\n  init {} // e\n  // f\n}",
      "fun f(\n  // a\n  b: Int, // c\n  /* d */ e: Int // f\n) // g\n{ // h\n  i() // j\n  // k\n}",
      "val a = b // c\n  ?.d // e\n  /* f */ ?: g !!",
      "val a get() = 1 // b\n  // c\nval d by e // f",
      "fun f() = when (a) { // b\n  c -> d // e\n  // f\n  else -> g }",
      "fun f() { a { // b\n } /* c */ { d -> // e\n f } ; ; g<h>(i) < j }",
      "val a = \"b \$c \${ /* d */ e } \$\$ \"\nval f = \"\"\"g \${h}\"\"\"",
      "error object A\nfun b(): C /* d */ | A = e // f\n  |.g |. /* h */ i(j) || k",
      "context(a: B) fun c() = object : D by e, F(g) { val `h i` = 1 }"
    )

    val differences = sources.flatMap { source ->
      listOf(false, true).flatMap { isScript ->
        differences(
          source = source,
          isScript = isScript
        )
        .map { "script $isScript `$source`: $it" }
      }
    }

    assertThat(differences)
      .isEmpty()
  }

  @Test
  fun `elements of a type are listed in tree order across classes`() {
    val source = "class A {\n  fun f() = run { val p = 1 }\n  val q = 2\n}\n\nfun g() {\n  fun h() {}\n}\n"

    val file = KotlinParser.parse(source)

    assertThat(
      listOf(
        file.elementsOfType<KtDeclaration>()
          .map { (it as KtNamedDeclaration).name },
        file.elementsOfType<KtNamedFunction>()
          .map(KtNamedFunction::name),
        file.elementsOfType<KtLambdaExpression>()
          .map(KtLambdaExpression::text)
      )
    )
    .isEqualTo(
      listOf(
        listOf("A", "f", "<anonymous>", "p", "q", "g", "h"),
        listOf("f", "g", "h"),
        listOf("{ val p = 1 }")
      )
    )
  }
}

internal fun differences(
  source: String,
  isScript: Boolean
): List<String> {
  val actual = KotlinParser.parse(
    source = source,
    isScript = isScript
  )
  val expected = CompilerParser.parseToPsi(
    source = source,
    isScript = isScript
  )
  val differences = mutableListOf<String>()
  compare(
    expected = expected,
    actual = actual,
    differences = differences
  )
  return differences
}

private fun compare(
  expected: ASTNode,
  actual: SyntaxNode,
  differences: MutableList<String>
) {
  val psi = expected.psi
  if (expected.treeParent != null && expected.key() != actual.key()) {
    differences += "expected ${expected.key()} but was ${actual.key()}"
    return
  }
  if (psi is PsiComment) return
  compareTypes(
    expected = psi,
    actual = actual,
    differences = differences
  )
  if (actual is KtElement && actual.elementType !in namedFromOutside) {
    compareAccessors(
      expected = psi,
      actual = actual,
      differences = differences
    )
  }
  val expectedChildren = generateSequence(
    expected.firstChildNode,
    ASTNode::getTreeNext
  )
  .toList()
  val actualChildren = actual
    .children()
    .toList()
  if (expectedChildren.map(ASTNode::key) != actualChildren.map(SyntaxNode::key)) {
    differences += "children of ${actual.key()}: expected ${expectedChildren.map(ASTNode::key)} " +
        "but was ${actualChildren.map(SyntaxNode::key)}"
    return
  }
  expectedChildren.zip(actualChildren) { expectedChild, actualChild ->
    compare(
      expected = expectedChild,
      actual = actualChild,
      differences = differences
    )
  }
}

private fun ASTNode.key() = "$elementType@$startOffset-${startOffset + textLength}"

private fun SyntaxNode.key() = "$elementType@$startOffset-$endOffset"

private fun compareTypes(
  expected: PsiElement,
  actual: SyntaxNode,
  differences: MutableList<String>
) {
  for ((type, compilerType) in elementTypes) {
    if (type.isInstance(actual) != compilerType.isInstance(expected)) {
      differences += "${actual.key()} is ${type.simpleName}: expected ${compilerType.isInstance(expected)}"
    }
  }
}

private fun compareAccessors(
  expected: PsiElement,
  actual: KtElement,
  differences: MutableList<String>
) {
  for ((accessor, compilerAccessor) in accessors(actual.javaClass, expected.javaClass)) {
    val actualValue = describe {
      accessor(actual)
    }
    val expectedValue = describe {
      compilerAccessor(expected)
    }
    if (actualValue != expectedValue) {
      differences += "${accessor.name} of ${actual.key()}: expected $expectedValue but was $actualValue"
    }
  }
}

private fun describe(value: () -> Any?): Any? = try {
  describe(value())
} catch (e: InvocationTargetException) {
  "throws".takeIf { e.cause != null }
}

private fun describe(value: Any?): Any? = when (value) {
  is SyntaxNode -> value.key()
  is PsiElement -> value.node.key()
  is List<*> -> value.map(::describe)
  is Array<*> -> value.map(::describe)
  is FqName -> value.asString()
  is Name -> value.asString()
  is String -> value
    .takeUnless { it == "<no name provided>" }
    ?: "<anonymous>"
  else -> value
}

/** Elements the compiler names after something outside them, the enum class or the file, which no rule needs. */
private val namedFromOutside = setOf(
  KtNodeTypes.ENUM_ENTRY_SUPERCLASS_REFERENCE_EXPRESSION,
  KtNodeTypes.SCRIPT
)

private val accessorCache = HashMap<Pair<Class<*>, Class<*>>, List<Pair<Method, Method>>>()

private fun accessors(
  type: Class<*>,
  compilerType: Class<*>
): List<Pair<Method, Method>> = accessorCache.getOrPut(type to compilerType) {
  type.methods
    .filter { method ->
      method.parameterCount == 0 &&
          !Modifier.isStatic(method.modifiers) &&
          method.declaringClass != Any::class.java &&
          method.declaringClass != SyntaxNode::class.java &&
          method.name.matches(Regex("(get|is|has)[A-Z].*"))
    }
    .mapNotNull { method ->
      val compilerMethod = compilerType
        .methods
        .firstOrNull { it.name == method.name && it.parameterCount == 0 && !it.isBridge }
        ?: return@mapNotNull null
      compilerMethod.isAccessible = true
      method to compilerMethod
    }
}

private val elementTypes = File("src/main/kotlin/com/siimkinks/kotlinformat/syntax/KtElements.kt")
  .readText()
  .let(Regex("""(?:class|interface) (Kt\w+)""")::findAll)
  .map { it.groupValues[1] }
  .map { name ->
    Class.forName("com.siimkinks.kotlinformat.syntax.$name") to Class.forName("org.jetbrains.kotlin.psi.$name")
  }
  .toList()
