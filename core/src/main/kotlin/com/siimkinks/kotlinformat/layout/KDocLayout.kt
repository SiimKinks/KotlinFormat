package com.siimkinks.kotlinformat.layout

private sealed interface KDocBlock {
  data object Blank : KDocBlock

  data class Preformatted(val line: String) : KDocBlock

  data class Paragraph(
    val prefix: String,
    val hang: String,
    val tag: Boolean,
    val list: Boolean,
    val text: StringBuilder = StringBuilder()
  ) : KDocBlock {
    lateinit var words: List<String>
  }
}

internal fun kdoc(text: String): Doc? {
  if (!text.startsWith("/**") || text.startsWith("/***") || text.endsWith("**/") || text.length < 5) return null
  val blocks = kdocBlocks(kdocLines(text)) ?: return null
  if (blocks.isEmpty()) return text("/** */")
  val multiLine = multiLineKDoc(blocks)
  val single = blocks.singleOrNull() as? KDocBlock.Paragraph
  if (single == null || single.list) return multiLine
  val oneLine = "/** ${single.words.joinToString(" ")} */"
  return Doc.IfFits(
    measure = text(oneLine),
    flatDoc = text(oneLine),
    breakDoc = multiLine
  )
}

internal fun kdocContent(text: String): String = text
  .removePrefix("/**")
  .removeSuffix("*/")
  .lines()
  .mapIndexed { index, line ->
    when (index) {
      0 -> line
      else -> line
        .trimStart()
        .removePrefix("*")
    }
  }
  .joinToString(" ")

private fun kdocLines(text: String): List<String> {
  val raw = text
    .removePrefix("/**")
    .removeSuffix("*/")
    .lines()
  val starless = raw
    .drop(1)
    .filter { it.isNotBlank() && !it.trimStart().startsWith("*") }
  val starlessIndent = starless.minOfOrNull { it.length - it.trimStart().length } ?: 0
  return raw.mapIndexed { index, line ->
    val trimmed = line.trimStart()
    when {
      index == 0 -> line.trim()
      trimmed.startsWith("*") -> trimmed
        .drop(1)
        .removePrefix(" ")
        .trimEnd()
      else -> line
        .drop(starlessIndent)
        .trimEnd()
    }
  }
}

private fun kdocBlocks(lines: List<String>): List<KDocBlock>? {
  val blocks = mutableListOf<KDocBlock>()
  var paragraph: KDocBlock.Paragraph? = null
  var fence: String? = null
  var inList = false
  fun add(block: KDocBlock) {
    paragraph = null
    blocks += block
  }
  fun start(block: KDocBlock.Paragraph, text: String) {
    add(block)
    paragraph = block
    block.text.append(text)
  }
  for (line in lines) {
    val trimmed = line.trimStart()
    val indent = line.length - trimmed.length
    val listMarker = listMarker.find(trimmed)
    val current = paragraph
    when {
      fence != null -> {
        add(KDocBlock.Preformatted(line))
        if (trimmed.startsWith(fence)) fence = null
      }
      line.isBlank() -> if (blocks.isNotEmpty() && blocks.last() != KDocBlock.Blank) add(KDocBlock.Blank)
      trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
        fence = trimmed.take(3)
        add(KDocBlock.Preformatted(line))
      }
      indent >= 4 && current == null -> add(KDocBlock.Preformatted(line))
      trimmed.first() in preformattedStarts || heading.containsMatchIn(trimmed) || horizontalRule.matches(trimmed) -> {
        inList = false
        add(KDocBlock.Preformatted(line))
      }
      tag.containsMatchIn(trimmed) -> {
        inList = false
        start(
          block = KDocBlock.Paragraph(
            prefix = "",
            hang = "",
            tag = true,
            list = false
          ),
          text = trimmed
        )
      }
      listMarker != null -> {
        inList = true
        val prefix = " ".repeat(indent) + listMarker.groupValues[1] + " "
        start(
          block = KDocBlock.Paragraph(
            prefix = prefix,
            hang = " ".repeat(prefix.length),
            tag = false,
            list = true
          ),
          text = trimmed.substring(listMarker.value.length)
        )
      }
      current != null -> current.text.append(" ").append(trimmed)
      else -> {
        val prefix = if (inList) " ".repeat(indent) else ""
        if (indent == 0) inList = false
        start(
          block = KDocBlock.Paragraph(
            prefix = prefix,
            hang = prefix,
            tag = false,
            list = false
          ),
          text = trimmed
        )
      }
    }
  }
  if (fence != null) return null
  blocks
    .filterIsInstance<KDocBlock.Paragraph>()
    .forEach { it.words = words(it.text.toString())?.takeIf(List<String>::isNotEmpty) ?: return null }
  while (blocks.lastOrNull() == KDocBlock.Blank) blocks.removeLast()
  val firstTag = blocks.indexOfFirst { it is KDocBlock.Paragraph && it.tag }
  if (firstTag > 0 && blocks[firstTag - 1] != KDocBlock.Blank) blocks.add(firstTag, KDocBlock.Blank)
  return blocks
}

private fun multiLineKDoc(blocks: List<KDocBlock>): Doc {
  val parts = mutableListOf(text("/**"))
  blocks.forEach { block ->
    parts += Doc.HardLine
    parts += when (block) {
      KDocBlock.Blank -> text(" *")
      is KDocBlock.Preformatted -> text(if (block.line.isEmpty()) " *" else " * ${block.line}")
      is KDocBlock.Paragraph -> fill(block)
    }
  }
  parts += Doc.HardLine
  parts += text(" */")
  return Doc.AtLineIndent(Doc.Concat(parts))
}

private fun fill(paragraph: KDocBlock.Paragraph): Doc {
  val units = paragraph.words
    .drop(1)
    .fold(mutableListOf(paragraph.words.first())) { units, word ->
      when {
        word.startsBlock() -> units[units.lastIndex] = "${units.last()} $word"
        else -> units += word
      }
      units
    }
  val parts = mutableListOf(text(" * ${paragraph.prefix}${units.first()}"))
  units
    .drop(1)
    .forEach { word ->
      parts += Doc.IfFits(
        measure = text(" $word"),
        flatDoc = text(" "),
        breakDoc = concat(Doc.HardLine, text(" * ${paragraph.hang}"))
      )
      parts += text(word)
    }
  return Doc.Concat(parts)
}

private fun String.startsBlock() = when (first()) {
  in preformattedStarts -> true
  '`' -> startsWith("```")
  '~' -> startsWith("~~~")
  '#' -> heading.containsMatchIn(this)
  '@' -> tag.containsMatchIn(this)
  '-', '*', '_' -> horizontalRule.matches(this) || listMarker.containsMatchIn("$this ")
  else -> (first() == '+' || first().isDigit()) && listMarker.containsMatchIn("$this ")
}

private fun words(text: String): List<String>? {
  val words = mutableListOf<String>()
  val word = StringBuilder()
  var span = 0
  var index = 0
  while (index < text.length) {
    val char = text[index]
    when {
      char == '`' -> {
        val run = text
          .drop(index)
          .takeWhile { it == '`' }
          .length
        span = when (span) {
          0 -> run
          run -> 0
          else -> span
        }
        word.append("`".repeat(run))
        index += run
        continue
      }
      char.isWhitespace() && span == 0 -> if (word.isNotEmpty()) {
        words += word.toString()
        word.clear()
      }
      else -> word.append(char)
    }
    index++
  }
  if (span != 0) return null
  if (word.isNotEmpty()) words += word.toString()
  return words
}

private val listMarker = Regex("^([-*+]|\\d+[.)])\\s+")

private val tag = Regex("^@\\w")

private val horizontalRule = Regex("^([-*_])(\\s*\\1){2,}\\s*$")

private val heading = Regex("^#{1,6}(\\s|$)")

private val preformattedStarts = setOf('|', '>')
