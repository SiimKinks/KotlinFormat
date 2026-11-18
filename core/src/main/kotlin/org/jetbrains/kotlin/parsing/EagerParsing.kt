package org.jetbrains.kotlin.parsing

import org.jetbrains.kotlin.com.intellij.lang.PsiBuilder

internal fun parseEagerly(
  builder: PsiBuilder,
  isScript: Boolean
) {
  val parsing = KotlinParsing.createForTopLevelNonLazy(SemanticWhitespaceAwarePsiBuilderImpl(builder))
  when {
    isScript -> parsing.parseScript()
    else -> parsing.parseFile()
  }
}
