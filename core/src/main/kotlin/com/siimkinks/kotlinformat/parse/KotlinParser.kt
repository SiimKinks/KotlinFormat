package com.siimkinks.kotlinformat.parse

import com.siimkinks.kotlinformat.syntax.KtFile
import com.siimkinks.kotlinformat.syntax.SyntaxTreeBuilder
import com.siimkinks.kotlinformat.syntax.Tokens
import org.jetbrains.kotlin.parsing.parseEagerly

internal object KotlinParser {
  fun parse(
    source: String,
    isScript: Boolean = false
  ): KtFile {
    val file = try {
      val builder = SyntaxTreeBuilder(
        source = source,
        tokens = Tokens(source)
      )
      parseEagerly(
        builder = builder,
        isScript = isScript
      )
      builder.build(isScript)
    } catch (_: StackOverflowError) {
      null
    }
    return file
      ?: CompilerParser.parse(
        source = source,
        isScript = isScript
      )
  }
}

internal class ParseError(
  val offset: Int,
  val description: String
) : RuntimeException(description)
