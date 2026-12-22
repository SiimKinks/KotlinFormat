package org.jetbrains.kotlin.parsing

internal fun parseEagerly(
  builder: SemanticWhitespaceAwarePsiBuilder,
  isScript: Boolean
) {
  val parsing = KotlinParsing.createForTopLevelNonLazy(builder)
  when {
    isScript -> parsing.parseScript()
    else -> parsing.parseFile()
  }
}
