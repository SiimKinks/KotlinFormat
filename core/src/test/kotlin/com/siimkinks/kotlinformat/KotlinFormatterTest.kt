package com.siimkinks.kotlinformat

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class KotlinFormatterTest {
  @Test
  fun `syntax errors are reported with position`() {
    val error = assertThrows<FormatException.SyntaxError> { formatter.format("fun f( {\n}\n") }

    assertThat(error.line).isEqualTo(1)
  }

  @Test
  fun `line endings are normalized`() {
    assertThat(formatter.format("val a = 1\r\nval b = 2\r\n")).isEqualTo("val a = 1\nval b = 2\n")
  }

  @Test
  fun `disabled rules do not run`() {
    KotlinFormatter(FormatConfig(disabledRules = setOf("sortImports"))).use { unsorted ->
      assertThat(unsorted.format("import b.B\nimport a.A\n")).isEqualTo("import b.B\nimport a.A\n")
    }
  }

  @Test
  fun `type inference levels remove progressively more types`() {
    val source = """
      |class A {
      |  private val retries: Int = 3
      |  private val parser: Parser = Parser()
      |  private val names: List<String> = users.map(User::name)
      |  private val empty: List<String> = emptyList()
      |  private var state: State = Idle()
      |}
      |""".trimMargin()
    val formatted = TypeInference.entries.associateWith { level ->
      KotlinFormatter(FormatConfig(typeInference = level)).use { it.format(source) }
    }

    assertThat(formatted).isEqualTo(
      mapOf(
        TypeInference.LITERALS to source.replace("retries: Int", "retries"),
        TypeInference.NAMED_CALLS to source
          .replace("retries: Int", "retries")
          .replace("parser: Parser", "parser")
          .replace("empty: List<String> = emptyList()", "empty = emptyList<String>()"),
        TypeInference.EXPRESSIONS to source
          .replace("retries: Int", "retries")
          .replace("parser: Parser", "parser")
          .replace("empty: List<String> = emptyList()", "empty = emptyList<String>()")
          .replace("names: List<String>", "names")
      )
    )
  }

  @Test
  fun `collection factory type arguments are dropped only when the arguments infer them`() {
    val source = """
      |class A {
      |  private val ids: List<Int> = listOf(1, 2)
      |  private val longs: List<Long> = listOf(1, 2)
      |  private val users: List<User> = listOf(user)
      |  private val optional: List<User?> = listOf(user)
      |  private var current: MutableList<User> = mutableListOf(user)
      |}
      |""".trimMargin()
    val formatted = listOf(TypeInference.NAMED_CALLS, TypeInference.EXPRESSIONS).associateWith { level ->
      KotlinFormatter(FormatConfig(typeInference = level)).use { it.format(source) }
    }

    assertThat(formatted).isEqualTo(
      mapOf(
        TypeInference.NAMED_CALLS to """
          |class A {
          |  private val ids = listOf(1, 2)
          |  private val longs = listOf<Long>(1, 2)
          |  private val users = listOf<User>(user)
          |  private val optional = listOf<User?>(user)
          |  private var current = mutableListOf<User>(user)
          |}
          |""".trimMargin(),
        TypeInference.EXPRESSIONS to """
          |class A {
          |  private val ids = listOf(1, 2)
          |  private val longs = listOf<Long>(1, 2)
          |  private val users = listOf(user)
          |  private val optional = listOf<User?>(user)
          |  private var current = mutableListOf<User>(user)
          |}
          |""".trimMargin()
      )
    )
  }

  @Test
  fun `public types are removed only without explicit API mode`() {
    val source = "class A {\n  val retries: Int = 3\n}\n"
    val formatted = listOf(true, false).map { explicitApi ->
      KotlinFormatter(FormatConfig(explicitApi = explicitApi)).use { it.format(source) }
    }

    assertThat(formatted)
      .containsExactly(
        source,
        "class A {\n  val retries = 3\n}\n"
      )
      .inOrder()
  }

  @Test
  fun `trailing commas follow configuration only in broken lists`() {
    val source = "class Point(val x: Int, val y: Int,)\nfun single(a: Int,) = call(a, b,)\nfun named() = Point(x = 1, y = 2,)\n"
    val formatted = listOf(false, true).map { enabled ->
      KotlinFormatter(FormatConfig(trailingCommas = enabled)).use { it.format(source) }
    }

    assertThat(formatted)
      .containsExactly(
        "class Point(\n  val x: Int,\n  val y: Int\n)\n\nfun single(a: Int) = call(a, b)\n\n" +
          "fun named() = Point(\n  x = 1,\n  y = 2\n)\n",
        "class Point(\n  val x: Int,\n  val y: Int,\n)\n\nfun single(a: Int) = call(a, b)\n\n" +
          "fun named() = Point(\n  x = 1,\n  y = 2,\n)\n"
      )
      .inOrder()
  }

  @Test
  fun `trailing commas in enums follow configuration`() {
    val source = "enum class A { B, C }\nenum class D { E, F, ; fun g() = E }\n"
    val formatted = listOf(false, true).map { enabled ->
      KotlinFormatter(FormatConfig(trailingCommas = enabled)).use { it.format(source) }
    }

    assertThat(formatted)
      .containsExactly(
        "enum class A {\n  B,\n  C\n}\n\nenum class D {\n  E,\n  F;\n\n  fun g() = E\n}\n",
        "enum class A {\n  B,\n  C,\n}\n\nenum class D {\n  E,\n  F,\n  ;\n\n  fun g() = E\n}\n"
      )
      .inOrder()
  }

  @Test
  fun `range spacing follows configuration`() {
    val source = "val digits = (0..9).toList()\nval tail = n + 1 ..< n + k\n"
    val formatted = listOf(true, false).map { spaced ->
      KotlinFormatter(FormatConfig(spaceAroundRanges = spaced)).use { it.format(source) }
    }

    assertThat(formatted)
      .containsExactly(
        "val digits = (0 .. 9).toList()\nval tail = n + 1 ..< n + k\n",
        "val digits = (0..9).toList()\nval tail = n + 1..<n + k\n"
      )
      .inOrder()
  }

  companion object {
    private val formatter = KotlinFormatter()

    @JvmStatic
    @AfterAll
    fun tearDown() {
      formatter.close()
    }
  }
}
