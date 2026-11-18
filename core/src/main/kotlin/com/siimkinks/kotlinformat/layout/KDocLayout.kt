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
  if (
    !text.startsWith("/**") ||
    text.startsWith("/***") ||
    text.endsWith("**/") ||
    text.length < 5
  ) {
    return null
  }
  val blocks = kdocBlocks(kdocLines(text)) ?: return null
  if (blocks.isEmpty()) return text("/** */")
  val multiLine = multiLineKDoc(blocks)
  val single = blocks.singleOrNull() as? KDocBlock.Paragraph
  if (single == null || single.list) return multiLine
  val oneLine = text("/** ${single.words.joinToString(" ")} */")
  return Doc.IfFits(
    measure = oneLine,
    flatDoc = oneLine,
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
    .split('\n')
  val starless = raw
    .drop(1)
    .filter {
      it.isNotBlank() &&
          !it
            .trimStart()
            .startsWith("*")
    }
  val starlessIndent = starless
    .minOfOrNull {
      it.length -
          it.trimStart()
            .length
    }
    ?: 0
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
      trimmed.first() in preformattedStarts ||
          trimmed.isHeading() ||
          trimmed.isHorizontalRule() -> {
            inList = false
            add(KDocBlock.Preformatted(line))
          }
      trimmed.isTag() -> {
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
      else -> {
        val listMarker = trimmed
          .takeIf(String::mayStartList)
          ?.let(listMarker::find)
        when {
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
          current != null -> current
            .text
            .append(" ")
            .append(trimmed)
          else -> {
            val prefix = when {
              inList -> " ".repeat(indent)
              else -> ""
            }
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
    }
  }
  if (fence != null) return null
  blocks
    .filterIsInstance<KDocBlock.Paragraph>()
    .forEach {
      it.words = words(it.text.toString())
        ?.takeIf(List<String>::isNotEmpty)
        ?: return null
    }
  while (blocks.lastOrNull() == KDocBlock.Blank) {
    blocks.removeLast()
  }
  val firstTag = blocks.indexOfFirst { it is KDocBlock.Paragraph && it.tag }
  if (firstTag > 0 && blocks[firstTag - 1] != KDocBlock.Blank) {
    blocks.add(firstTag, KDocBlock.Blank)
  }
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
  val units = paragraph
    .words
    .drop(1)
    .fold(mutableListOf(paragraph.words.first())) { units, word ->
      when {
        word.startsBlock() -> units[units.lastIndex] = "${units.last()} $word"
        else -> units += word
      }
      units
    }
  val parts = ArrayList<Doc>(units.size * 2 - 1)
  parts += text(" * ${paragraph.prefix}${units.first()}")
  val space = text(" ")
  val lineBreak = concat(Doc.HardLine, text(" * ${paragraph.hang}"))
  for (index in 1 until units.size) {
    val word = units[index]
    parts += Doc.IfFits(
      measure = text(" $word"),
      flatDoc = space,
      breakDoc = lineBreak
    )
    parts += text(word)
  }
  return Doc.Concat(parts)
}

private fun String.startsBlock() = when (first()) {
  in preformattedStarts -> true
  '`' -> startsWith("```")
  '~' -> startsWith("~~~")
  '#' -> isHeading()
  '@' -> isTag()
  '-',
  '*',
  '_' -> horizontalRule.matches(this) ||
      listMarker.containsMatchIn("$this ")
  else -> (first() == '+' || first().isDigit()) &&
      listMarker.containsMatchIn("$this ")
}

private fun words(text: String): List<String>? {
  val words = mutableListOf<String>()
  var start = -1
  var span = 0
  var index = 0
  while (index < text.length) {
    val char = text[index]
    when {
      char == '`' -> {
        var end = index
        while (end < text.length && text[end] == '`') {
          end++
        }
        val run = end - index
        span = when (span) {
          0 -> run
          run -> 0
          else -> span
        }
        if (start < 0) start = index
        index = end
        continue
      }
      char.isWhitespace() && span == 0 -> if (start >= 0) {
        words += text.substring(start, index)
        start = -1
      }
      else -> if (start < 0) start = index
    }
    index++
  }
  if (span != 0) return null
  if (start >= 0) words += text.substring(start)
  return words
}

private fun String.isHeading() = startsWith('#') && heading.containsMatchIn(this)

private fun String.isTag() = startsWith('@') && tag.containsMatchIn(this)

private fun String.isHorizontalRule() = isNotEmpty() &&
    first()
      .let { it == '-' || it == '*' || it == '_' } &&
    horizontalRule.matches(this)

private fun String.mayStartList() = isNotEmpty() &&
    first()
      .let { it == '-' || it == '*' || it == '+' || it in '0' .. '9' }

private val listMarker = Regex("^([-*+]|\\d+[.)])\\s+")

private val tag = Regex("^@\\w")

private val horizontalRule = Regex("^([-*_])(\\s*\\1){2,}\\s*$")

private val heading = Regex("^#{1,6}(\\s|$)")

private val preformattedStarts = setOf('|', '>')
