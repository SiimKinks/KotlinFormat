package com.siimkinks.kotlinformat

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class KotlinFormatterTest {
  @Test
  fun `syntax errors are reported with position`() {
    val error = assertThrows<FormatException.SyntaxError> {
      formatter.format("fun f( {\n}\n")
    }

    assertThat(error.line)
      .isEqualTo(1)
  }

  @Test
  fun `syntax errors on an indented first line are reported at their input column`() {
    val messages = mapOf(
      "unindented" to "fun f( {\n}\n",
      "indented" to "  fun f( {\n}\n"
    )
    .mapValues { (_, source) ->
      assertThrows<FormatException.SyntaxError> {
        formatter.format(source)
      }
      .message
    }

    assertThat(messages).isEqualTo(
      mapOf(
        "unindented" to "1:7: Expecting ')'",
        "indented" to "1:9: Expecting ')'"
      )
    )
  }

  @Test
  fun `syntax errors inside bodies and lambdas are reported where the parser finds them`() {
    val messages = mapOf(
      "function body" to "fun f() {\n  val x = \n}\n",
      "lambda" to "fun f() {\n  list.map { it + }\n}\n",
      "nested lambdas" to "fun f() {\n  run {\n    run { a(, ) }\n  }\n}\n",
      "expression body lambda" to "class A {\n  fun g() = listOf(1).map { x -> if (x) }\n}\n",
      "unclosed block" to "fun f() {\n  if (a) {\n",
      "before a later declaration" to "fun f() { g(; }\nfun h() {}\n",
      "string template" to $$"fun f() {\n  val s = \"${ { a + } }\"\n}\n",
      "lambda in lambda" to "val x = { a -> { b -> c( } }\n",
      "extra brace" to "fun f() { } }\n",
      "when entry" to "fun f() { when (x) { 1 -> } }\n",
      "truncated argument list" to "fun f() {\n  g(\n    ",
      "truncated after an argument" to "fun f() {\n  g(a,\n  "
    )
    .mapValues { (_, source) ->
      assertThrows<FormatException.SyntaxError> {
        formatter.format(source)
      }
      .message
    }

    assertThat(messages).isEqualTo(
      mapOf(
        "function body" to "2:10: Expecting an expression",
        "lambda" to "2:18: Expecting an element",
        "nested lambdas" to "3:13: Expecting an argument",
        "expression body lambda" to "2:41: Expecting an expression",
        "unclosed block" to "2:11: Expecting '}'",
        "before a later declaration" to "1:13: Expecting an argument",
        "string template" to "2:20: Expecting an element",
        "lambda in lambda" to "1:26: Expecting an argument",
        "extra brace" to "1:13: Expecting a top level declaration",
        "when entry" to "1:26: Expecting an element",
        "truncated argument list" to "2:5: Expecting an argument",
        "truncated after an argument" to "2:7: Expecting an argument"
      )
    )
  }

  @Test
  fun `re-indenting the whole input does not change the output`() {
    val source = "/* file\n   start */\nfun f() {\n  /* first\n     second */\n  call(\n    a, /* after\n" +
        "      code */\n    b\n  )\n}\n"
    val sources = listOf(0, 3, 8).associate { indent ->
      "indented by $indent" to source
        .lines()
        .joinToString("\n") { line ->
          if (line.isEmpty()) line else " ".repeat(indent) + line
        }
    }

    assertThat(
      sources.mapValues {
        formatter.format(it.value)
      }
    )
    .isEqualTo(
      sources.mapValues {
        """
          |/* file
          |   start */
          |fun f() {
          |  /* first
          |     second */
          |  call(
          |    a, /* after
          |      code */
          |    b
          |  )
          |}
          |
        """.trimMargin()
      }
    )
  }

  @Test
  fun `block comment continuation lines move with the line the comment starts on`() {
    val source = """
      |class A {
      |    fun f() {
      |        /* first
      |           second
      |             third */
      |        call() /* after
      |                  code */
      |    }
      |}
      |
    """.trimMargin()

    assertThat(formatter.format(source)).isEqualTo(
      """
        |class A {
        |  fun f() {
        |    /* first
        |       second
        |         third */
        |    call() /* after
        |              code */
        |  }
        |}
        |
      """.trimMargin()
    )
  }

  @Test
  fun `continuation lines left of the comment's line stop at its indentation and stay there`() {
    val once = formatter.format(
      "class A {\n        /* opening\n    left of the line,\n      deeper\n    */\n  val a = 1\n}\n"
    )

    val expected = "class A {\n  /* opening\n  left of the line,\n  deeper\n  */\n  val a = 1\n}\n"
    assertThat(listOf(once, formatter.format(once)))
      .containsExactly(expected, expected)
      .inOrder()
  }

  @Test
  fun `unparseable output is reported as a formatter error at its output position`() {
    val error = assertThrows<FormatException.InvalidOutput> {
      formatter.format("fun f() { if (a) while (x()); else y() }\n")
    }

    assertThat(error.message)
      .isEqualTo(
        "Formatter produced invalid output for this file (internal formatter error, file left unchanged): " +
            "Expecting an expression at line 2, column 22 of the formatted output: if (a) while (x()) else y()"
      )
  }

  @Test
  fun `line endings are normalized`() {
    assertThat(formatter.format("val a = 1\r\nval b = 2\r\n"))
      .isEqualTo("val a = 1\nval b = 2\n")
  }

  @Test
  fun `a byte order mark is dropped`() {
    val sources = mapOf(
      "before code" to "\uFEFFval a = 1\n",
      "before indentation" to "\uFEFF  val a = 1\n",
      "before a comment" to "\uFEFF// a\nval a = 1\n"
    )

    assertThat(
      sources.mapValues {
        formatter.format(it.value)
      }
    )
    .isEqualTo(
      mapOf(
        "before code" to "val a = 1\n",
        "before indentation" to "val a = 1\n",
        "before a comment" to "// a\nval a = 1\n"
      )
    )
  }

  @Test
  fun `syntax errors after a byte order mark are reported at their column without it`() {
    val error = assertThrows<FormatException.SyntaxError> {
      formatter.format("\uFEFFfun f( {\n}\n")
    }

    assertThat(error.message)
      .isEqualTo("1:7: Expecting ')'")
  }

  @Test
  fun `long operator chains format without running out of stack`() {
    val operands = (0 until 3_000).map { "a$it" }
    val sources = mapOf(
      "+" to "val s = ${operands.joinToString(" + ")}\n",
      "&&" to "val b = ${operands.joinToString(" && ")}\n",
      "?:" to "val e = ${operands.joinToString(" ?: ")}\n"
    )

    assertThat(
      sources.mapValues {
        formatter.format(it.value)
      }
    )
    .isEqualTo(
      mapOf(
        "+" to "val s = ${operands.joinToString(" +\n    ")}\n",
        "&&" to "val b = ${operands.joinToString(" &&\n    ")}\n",
        "?:" to "val e = ${operands.joinToString("\n  ?: ")}\n"
      )
    )
  }

  @Test
  fun `disabled rules do not run`() {
    val unsorted = KotlinFormatter(FormatConfig(disabledRules = setOf("sortImports")))

    assertThat(unsorted.format("import b.B\nimport a.A\n\nval x = A(B)\n"))
      .isEqualTo("import b.B\nimport a.A\n\nval x = A(B)\n")
  }

  @Test
  fun `disabled rewrite rules leave their input alone`() {
    val sources = mapOf(
      "redundantAnyBound" to "fun <T : Any?> f() {}\n",
      "emptyAnnotationParentheses" to "@Test()\nfun f() {}\n",
      "numberLiteralCase" to "val a = listOf(0XFF, 1U, 1.5E3F)\n",
      "redundantPublic" to "public class A\n"
    )
    val formatted = sources.mapValues { (rule, source) ->
      KotlinFormatter(
        FormatConfig(
          explicitApi = false,
          disabledRules = setOf(rule)
        )
      )
      .format(source)
    }

    assertThat(formatted)
      .isEqualTo(sources)
  }

  @Test
  fun `integer literals of every form keep a declared type they do not infer`() {
    val sources = mapOf(
      "unsigned decimal" to "fun f() { val a: UInt = 255u }\n",
      "unsigned hex" to "fun f() { val a: UInt = 0xFFu }\n",
      "unsigned binary" to "fun f() { val a: UInt = 0b1U }\n",
      "unsigned long hex" to "fun f() { val a: ULong = 0xFFFF_FFFF_FFFF_FFFFuL }\n",
      "long hex without suffix" to "fun f() { val a: Long = 0x7FFF_FFFF_FFFF_FFFF }\n",
      "out of range hex" to "fun f() { val a: Long = 0x8000_0000_0000_0000 }\n",
      "int hex" to "fun f() { val a: Int = 0x7FFF_FFFF }\n",
      "long hex" to "fun f() { val a: Long = 0x7FFF_FFFF_FFFF_FFFFL }\n"
    )

    assertThat(
      sources.mapValues {
        formatter.format(it.value)
      }
    )
    .isEqualTo(
      mapOf(
        "unsigned decimal" to "fun f() {\n  val a: UInt = 255u\n}\n",
        "unsigned hex" to "fun f() {\n  val a: UInt = 0xFFu\n}\n",
        "unsigned binary" to "fun f() {\n  val a: UInt = 0b1u\n}\n",
        "unsigned long hex" to "fun f() {\n  val a: ULong = 0xFFFF_FFFF_FFFF_FFFFuL\n}\n",
        "long hex without suffix" to "fun f() {\n  val a: Long = 0x7FFF_FFFF_FFFF_FFFF\n}\n",
        "out of range hex" to "fun f() {\n  val a: Long = 0x8000_0000_0000_0000\n}\n",
        "int hex" to "fun f() {\n  val a = 0x7FFF_FFFF\n}\n",
        "long hex" to "fun f() {\n  val a = 0x7FFF_FFFF_FFFF_FFFFL\n}\n"
      )
    )
  }

  @Test
  fun `a typed getter keeps the property type when getter types are not removed`() {
    val source = "class A {\n  private val max: Int get(): Int = 10\n}\n"
    val formatted = listOf(emptySet(), setOf("redundantAccessorType")).map { disabledRules ->
      KotlinFormatter(FormatConfig(disabledRules = disabledRules))
        .format(source)
    }

    assertThat(formatted)
      .containsExactly(
        "class A {\n  private val max get() = 10\n}\n",
        source
      )
      .inOrder()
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
      KotlinFormatter(FormatConfig(typeInference = level))
        .format(source)
    }

    assertThat(formatted).isEqualTo(
      mapOf(
        TypeInference.LITERALS to source.replace("retries: Int", "retries"),
        TypeInference.NAMED_CALLS to source
          .replace("retries: Int", "retries")
          .replace("parser: Parser", "parser")
          .replace(
            "empty: List<String> = emptyList()",
            "empty = emptyList<String>()"
          ),
        TypeInference.EXPRESSIONS to source
          .replace("retries: Int", "retries")
          .replace("parser: Parser", "parser")
          .replace(
            "empty: List<String> = emptyList()",
            "empty = emptyList<String>()"
          )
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
    val formatted = listOf(
      TypeInference.NAMED_CALLS,
      TypeInference.EXPRESSIONS
    )
    .associateWith { level ->
      KotlinFormatter(FormatConfig(typeInference = level))
        .format(source)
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
      KotlinFormatter(FormatConfig(explicitApi = explicitApi))
        .format(source)
    }

    assertThat(formatted)
      .containsExactly(source, "class A {\n  val retries = 3\n}\n")
      .inOrder()
  }

  @Test
  fun `explicit API mode keeps every public modifier`() {
    val counts = listOf(
      "redundant-public.input.kt",
      "redundant-public-script.input.kts"
    )
    .associateWith { name ->
      val source = checkNotNull(javaClass.getResource("/fixtures/$name"))
        .readText()
      val formatted = formatter.format(
        source = source,
        isScript = name.endsWith(".kts")
      )
      publicModifiers(source) to publicModifiers(formatted)
    }

    assertThat(counts.mapValues { it.value.second })
      .isEqualTo(counts.mapValues { it.value.first })
  }

  private fun publicModifiers(
    source: String
  ) = Regex("\\bpublic\\b")
    .findAll(source)
    .count()

  @Test
  fun `trailing commas follow configuration only in broken lists`() {
    val source = "class Point(val x: Int, val y: Int,)\n" +
        "fun single(a: Int,) = call(a, b,)\n" +
        "fun named() = Point(x = 1, y = 2,)\n"
    val formatted = listOf(false, true).map { enabled ->
      KotlinFormatter(FormatConfig(trailingCommas = enabled))
        .format(source)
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
      KotlinFormatter(FormatConfig(trailingCommas = enabled))
        .format(source)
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
      KotlinFormatter(FormatConfig(spaceAroundRanges = spaced))
        .format(source)
    }

    assertThat(formatted)
      .containsExactly(
        "val digits = (0 .. 9).toList()\nval tail = n + 1 ..< n + k\n",
        "val digits = (0..9).toList()\nval tail = n + 1..<n + k\n"
      )
      .inOrder()
  }

  @Test
  fun `a source larger than the platform's limit for parsed files is formatted`() {
    val comment = "// ${"x".repeat(3_000_000)}\n"

    assertThat(formatter.format("${comment}val  a = 1\n"))
      .isEqualTo("${comment}val a = 1\n")
  }

  @Test
  fun `threads share a formatter`() {
    val sources = List(200) { index ->
      when {
        index % 10 == 0 -> "val a$index = (\n"
        else -> "val  a$index:Int = $index;"
      }
    }

    fun outcome(source: String) = try {
      formatter.format(source)
    } catch (e: FormatException.SyntaxError) {
      e.message
    }

    assertThat(
      sources
        .parallelStream()
        .map(::outcome)
        .toList()
    )
    .isEqualTo(sources.map(::outcome))
  }

  companion object {
    private val formatter = KotlinFormatter()
  }
}
