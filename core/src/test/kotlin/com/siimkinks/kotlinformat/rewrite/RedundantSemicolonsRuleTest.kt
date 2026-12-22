package com.siimkinks.kotlinformat.rewrite

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.parse.KotlinParser
import com.siimkinks.kotlinformat.rewrite.rules.RedundantSemicolonsRule
import com.siimkinks.kotlinformat.syntax.KtDeclaration
import com.siimkinks.kotlinformat.syntax.KtProperty
import com.siimkinks.kotlinformat.syntax.children
import org.junit.jupiter.api.Test

class RedundantSemicolonsRuleTest {
  @Test
  fun `semicolons that end an empty body stay`() {
    val sources = mapOf(
      "empty then" to "fun f() { if (a); y() }",
      "empty then before else" to "fun f() { if (a); else y() }",
      "empty else" to "fun f() { if (a) x() else ; y() }",
      "empty loop" to "fun f() { while (x()); y() }",
      "labeled empty loop" to "fun f() { l@ while (x()); y() }",
      "empty loop in a branch" to "fun f() { if (a) while (x()); y() }",
      "empty loop before else" to "fun f() { if (a) for (i in l); else y() }"
    )

    assertThat(
      sources.mapValues {
        rewrite(it.value)
      }
    )
    .isEqualTo(sources)
  }

  @Test
  fun `semicolons before else are removed`() {
    val sources = mapOf(
      "statement" to "fun f() { if (a) x(); else y() }",
      "chain" to "fun f() { if (a) x();else if (b) y(); else z() }",
      "block" to "fun f() { if (a) { x() }; else y() }",
      "expression" to "val v = if (a) b;else c"
    )

    assertThat(
      sources.mapValues {
        rewrite(it.value)
      }
    )
    .isEqualTo(
      mapOf(
        "statement" to "fun f() { if (a) x() else y() }",
        "chain" to "fun f() { if (a) x() else if (b) y() else z() }",
        "block" to "fun f() { if (a) { x() } else y() }",
        "expression" to "val v = if (a) b else c"
      )
    )
  }

  @Test
  fun `semicolons between accessors become line breaks and keep both accessors on the property`() {
    val sources = mapOf(
      "same line" to "var a = 0\n  get() = field + 1; set(value) { field = value }\n",
      "own lines" to "var a = 0\n  get() = field + 1;\n  set(value) { field = value }\n",
      "comment after" to "var a = 0\n  get() = field + 1; // why\n  set(value) { field = value }\n",
      "setter first" to "var a = 0\n  set(value) = println(value); get() = 1\n",
      "after the last accessor" to "var a = 0\n  get() = field + 1;\nval b = 1\n"
    )

    assertThat(
      sources.mapValues { (_, source) ->
        val rewritten = rewrite(source)
        rewritten to (
          KotlinParser
            .parse(rewritten)
            .children()
            .filterIsInstance<KtDeclaration>()
            .toList()
            .first() as KtProperty
        )
        .accessors
        .size
      }
    )
    .isEqualTo(
      mapOf(
        "same line" to ("var a = 0\n  get() = field + 1\n set(value) { field = value }\n" to 2),
        "own lines" to ("var a = 0\n  get() = field + 1\n  set(value) { field = value }\n" to 2),
        "comment after" to ("var a = 0\n  get() = field + 1 // why\n  set(value) { field = value }\n" to 2),
        "setter first" to ("var a = 0\n  set(value) = println(value)\n get() = 1\n" to 2),
        "after the last accessor" to ("var a = 0\n  get() = field + 1;\nval b = 1\n" to 1)
      )
    )
  }

  @Test
  fun `a semicolon alone on its line goes with the line`() {
    val sources = mapOf(
      "before a comment" to "fun f() {\n  a()\n  ;\n  // note\n  b()\n}\n",
      "before a statement" to "fun f() {\n  a()\n  ;\n  b()\n}\n",
      "before the closing brace" to "fun f() {\n  a()\n  ;\n}\n",
      "after a comment" to "fun f() {\n  // note\n  ;\n  b()\n}\n",
      "several lines" to "fun f() {\n  a()\n  ;\n\t;\n  b()\n}\n",
      "blank line before" to "fun f() {\n  a()\n\n  ;\n  b()\n}\n",
      "blank line after" to "fun f() {\n  a()\n  ;\n\n  b()\n}\n",
      "end of file" to "val a = 1\n;",
      "comment on its line" to "fun f() {\n  a()\n  ; // note\n  b()\n}\n",
      "code on its line" to "fun f() {\n  a()\n  ; b()\n}\n"
    )

    assertThat(
      sources.mapValues {
        rewrite(it.value)
      }
    )
    .isEqualTo(
      mapOf(
        "before a comment" to "fun f() {\n  a()\n  // note\n  b()\n}\n",
        "before a statement" to "fun f() {\n  a()\n  b()\n}\n",
        "before the closing brace" to "fun f() {\n  a()\n}\n",
        "after a comment" to "fun f() {\n  // note\n  b()\n}\n",
        "several lines" to "fun f() {\n  a()\n  b()\n}\n",
        "blank line before" to "fun f() {\n  a()\n\n  b()\n}\n",
        "blank line after" to "fun f() {\n  a()\n\n  b()\n}\n",
        "end of file" to "val a = 1\n",
        "comment on its line" to "fun f() {\n  a()\n   // note\n  b()\n}\n",
        "code on its line" to "fun f() {\n  a()\n   b()\n}\n"
      )
    )
  }

  @Test
  fun `semicolons between top-level declarations go`() {
    val sources = mapOf(
      "file start" to ";\nval a = 1\n",
      "file start before code" to "; val a = 1\n",
      "several at file start" to ";\n;\nval a = 1\n",
      "after a file comment" to "// file\n;\nval a = 1\n",
      "after the package" to "package a\n\n;\n\nimport b.C\n",
      "after the imports" to "import b.C\n;\n;\nval a = C\n",
      "between declarations" to "fun f() {}\n;\nclass C;\nval a = 1\n",
      "only a semicolon" to ";\n"
    )

    assertThat(
      sources.mapValues {
        rewrite(it.value)
      }
    )
    .isEqualTo(
      mapOf(
        "file start" to "val a = 1\n",
        "file start before code" to " val a = 1\n",
        "several at file start" to "val a = 1\n",
        "after a file comment" to "// file\nval a = 1\n",
        "after the package" to "package a\n\n\nimport b.C\n",
        "after the imports" to "import b.C\nval a = C\n",
        "between declarations" to "fun f() {}\nclass C\nval a = 1\n",
        "only a semicolon" to ""
      )
    )
  }

  @Test
  fun `script semicolons between statements go`() {
    val sources = mapOf(
      "file start" to ";\nval a = 1\n",
      "between statements" to "val a = 1\n;\nprintln(a)\n;\n;\nval b = 2\n",
      "before a parenthesis" to "val a = 1\n;\n(a)\n"
    )

    assertThat(
      sources.mapValues {
        rewrite(
          source = it.value,
          isScript = true
        )
      }
    )
    .isEqualTo(
      mapOf(
        "file start" to "val a = 1\n",
        "between statements" to "val a = 1\nprintln(a)\nval b = 2\n",
        "before a parenthesis" to "val a = 1\n;\n(a)\n"
      )
    )
  }

  @Test
  fun `enum semicolons go when nothing follows them`() {
    val sources = mapOf(
      "after the last entry" to "enum class E { A; }",
      "after a trailing comma" to "enum class E { A, B,; }",
      "before members" to "enum class E { A; fun f() {} }",
      "no entries before members" to "enum class E { ; fun f() {} }",
      "no entries" to "enum class E { ; }",
      "after members" to "enum class E { A; fun f() {}; ; }"
    )

    assertThat(
      sources.mapValues {
        rewrite(it.value)
      }
    )
    .isEqualTo(
      mapOf(
        "after the last entry" to "enum class E { A }",
        "after a trailing comma" to "enum class E { A, B, }",
        "before members" to "enum class E { A; fun f() {} }",
        "no entries before members" to "enum class E { ; fun f() {} }",
        "no entries" to "enum class E {  }",
        "after members" to "enum class E { A; fun f() {}\n  }"
      )
    )
  }

  @Test
  fun `semicolons before a labeled or annotated lambda stay`() {
    val sources = mapOf(
      "labeled" to "fun f() { make(); l@{ kept() } }",
      "annotated" to "fun f() { make(); @A { kept() } }"
    )

    assertThat(
      sources.mapValues {
        rewrite(it.value)
      }
    )
    .isEqualTo(sources)
  }

  @Test
  fun `when entry semicolons go unless a lambda condition follows`() {
    val sources = mapOf(
      "between entries" to "val v = when (x) { 1 -> a; else -> b }",
      "before the closing brace" to "val v = when (x) { 1 -> a; }",
      "after a block body" to "val v = when (x) { 1 -> { a }; else -> b }",
      "before a comment" to "val v = when (x) { 1 -> a; // c\n  else -> b }",
      "before an inline comment" to "val v = when (x) { 1 -> a; /* c */ else -> b }",
      "starting a line" to "val v = when (x) {\n  1 -> a\n  ; else -> b\n}",
      "before a lambda" to "val v = when { a -> x(); { f } -> t }",
      "before a labeled lambda" to "val v = when { a -> x(); l@{ f } -> t }",
      "before an annotated lambda" to "val v = when { a -> x(); @A { f } -> t }"
    )

    assertThat(
      sources.mapValues {
        rewrite(it.value)
      }
    )
    .isEqualTo(
      mapOf(
        "between entries" to "val v = when (x) { 1 -> a\n else -> b }",
        "before the closing brace" to "val v = when (x) { 1 -> a }",
        "after a block body" to "val v = when (x) { 1 -> { a }\n else -> b }",
        "before a comment" to "val v = when (x) { 1 -> a // c\n  else -> b }",
        "before an inline comment" to "val v = when (x) { 1 -> a\n /* c */ else -> b }",
        "starting a line" to "val v = when (x) {\n  1 -> a\n   else -> b\n}",
        "before a lambda" to "val v = when { a -> x(); { f } -> t }",
        "before a labeled lambda" to "val v = when { a -> x(); l@{ f } -> t }",
        "before an annotated lambda" to "val v = when { a -> x(); @A { f } -> t }"
      )
    )
  }

  private fun rewrite(
    source: String,
    isScript: Boolean = false
  ) = source.applyEdits(
    RedundantSemicolonsRule.edits(
      KotlinParser.parse(
        source = source,
        isScript = isScript
      )
    )
  )
}
