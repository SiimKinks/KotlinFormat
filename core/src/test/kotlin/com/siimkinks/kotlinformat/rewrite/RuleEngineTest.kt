package com.siimkinks.kotlinformat.rewrite

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.FormatException
import com.siimkinks.kotlinformat.parse.KotlinParser
import org.jetbrains.kotlin.psi.KtFile
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class RuleEngineTest {
  @Test
  fun `failing rules are reported with the rule id and the input position of the failing edit`() {
    val failures = mapOf(
      "unparseable code" to replacing(
        old = "bar()",
        new = "bar(,)"
      ),
      "changed comment" to replacing(
        old = "note",
        new = "nope"
      ),
      "removed comment" to replacing(
        old = "/* note */ ",
        new = ""
      ),
      "added comment" to replacing(
        old = "bar()",
        new = "/* new */ bar()"
      ),
      "edits that never stop" to rule { file ->
        when {
          "bar()" in file.text -> edit(
            file = file,
            old = "bar()",
            new = "baz()"
          )
          else -> edit(
            file = file,
            old = "baz()",
            new = "bar()"
          )
        }
      }
    )

    val messages = failures.mapValues { (_, failing) ->
      val engine = RuleEngine(
        parser = parser,
        rules = listOf(
          replacing(
            old = "foo()",
            new = "foo(first, second)"
          ),
          failing
        ),
        maxPasses = 3
      )
      assertThrows<FormatException.RuleFailure> {
        engine.rewrite(
          source = "  fun f() {\n  foo(); /* note */ bar()\n}\n",
          isScript = false
        )
      }
      .message
    }

    val prefix = "Rewrite rule 'test' failed for this file (internal formatter error, file left unchanged): "
    assertThat(messages).isEqualTo(
      mapOf(
        "unparseable code" to "${prefix}produced code that does not parse (Expecting an argument) " +
            "at line 2, column 21 of the input: foo(); /* note */ bar()",
        "changed comment" to "${prefix}removed or changed a comment at line 2, column 10 of the input: " +
            "foo(); /* note */ bar()",
        "removed comment" to "${prefix}removed or changed a comment at line 2, column 10 of the input: " +
            "foo(); /* note */ bar()",
        "added comment" to "${prefix}removed or changed a comment at line 2, column 21 of the input: " +
            "foo(); /* note */ bar()",
        "edits that never stop" to "${prefix}still made edits after 3 passes at line 2, column 21 of the input: " +
            "foo(); /* note */ bar()"
      )
    )
  }

  @Test
  fun `passes repeat until every rule has run on the final text without editing it`() {
    val runs = mutableListOf<String>()
    val engine = RuleEngine(
      parser = parser,
      rules = listOf(
        recording(
          id = "first",
          runs = runs,
          old = "second()",
          new = "third()"
        ),
        recording(
          id = "second",
          runs = runs,
          old = "first()",
          new = "second()"
        ),
        recording(
          id = "untouched",
          runs = runs,
          old = "missing()",
          new = "found()"
        )
      )
    )

    val rewritten = engine.rewrite(
      source = "fun f() {\n  first()\n}\n",
      isScript = false
    )

    // The first rule edits again in pass 2 on what the second rule wrote in pass 1. After that edit, each rule runs once
    // more on the final text; repeating the rest of pass 3 would see the same text again.
    assertThat(
      listOf(rewritten.text, rewritten.file.text, runs)
    )
    .isEqualTo(
      listOf(
        "fun f() {\n  third()\n}\n",
        "fun f() {\n  third()\n}\n",
        listOf(
          "first",
          "second",
          "untouched",
          "first",
          "second",
          "untouched",
          "first"
        )
      )
    )
  }

  @Test
  fun `every rule runs once on a file that no rule edits`() {
    val runs = mutableListOf<String>()
    val engine = RuleEngine(
      parser = parser,
      rules = listOf("one", "two").map {
        recording(
          id = it,
          runs = runs,
          old = "missing()",
          new = "found()"
        )
      }
    )

    val rewritten = engine.rewrite(
      source = "fun f() = Unit\n",
      isScript = false
    )

    assertThat(rewritten.text to runs)
      .isEqualTo("fun f() = Unit\n" to listOf("one", "two"))
  }

  @Test
  fun `no rules leave the text unchanged`() {
    val rewritten = RuleEngine(
      parser = parser,
      rules = emptyList()
    )
    .rewrite(
      source = "  fun f() = Unit\n",
      isScript = false
    )

    assertThat(rewritten.text)
      .isEqualTo("fun f() = Unit\n")
  }

  @Test
  fun `a comment is compared with the tree the previous edit produced`() {
    // The first rule moves the comment; the second removes it. The failure names the second rule and the comment's
    // position in the input, although the tree it was compared with was never walked for comments before.
    val engine = RuleEngine(
      parser = parser,
      rules = listOf(
        replacing(
          old = "foo()",
          new = "foo(first, second)"
        ),
        rule(ruleId = "remover") { file ->
          edit(
            file = file,
            old = "/* note */ ",
            new = ""
          )
        }
      )
    )

    val message = assertThrows<FormatException.RuleFailure> {
      engine.rewrite(
        source = "fun f() {\n  foo(); /* note */ bar()\n}\n",
        isScript = false
      )
    }
    .message

    assertThat(message)
      .isEqualTo(
        "Rewrite rule 'remover' failed for this file (internal formatter error, file left unchanged): removed or " +
            "changed a comment at line 2, column 10 of the input: foo(); /* note */ bar()"
      )
  }

  private fun recording(
    id: String,
    runs: MutableList<String>,
    old: String,
    new: String
  ) = rule(id) { file ->
    runs += id
    edit(
      file = file,
      old = old,
      new = new
    )
  }

  private fun replacing(old: String, new: String) = rule { file ->
    edit(
      file = file,
      old = old,
      new = new
    )
  }

  private fun edit(
    file: KtFile,
    old: String,
    new: String
  ): List<TextEdit> {
    val start = file.text.indexOf(old)
    return when {
      start < 0 ||
          (new.contains(old) && file.text.contains(new)) -> emptyList()
      else -> listOf(
        TextEdit(
          start = start,
          end = start + old.length,
          replacement = new
        )
      )
    }
  }

  private fun rule(
    ruleId: String = "test",
    edits: (KtFile) -> List<TextEdit>
  ) = object : Rule {
    override val id = ruleId

    override fun edits(file: KtFile) = edits(file)
  }

  companion object {
    private val parser = KotlinParser()

    @JvmStatic
    @AfterAll
    fun tearDown() {
      parser.close()
    }
  }
}
