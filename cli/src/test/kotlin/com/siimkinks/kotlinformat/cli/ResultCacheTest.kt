package com.siimkinks.kotlinformat.cli

import com.google.common.truth.Truth.assertThat
import com.siimkinks.kotlinformat.FormatConfig
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ResultCacheTest {
  @TempDir
  lateinit var directory: File

  @Test
  fun `knows only the inputs recorded as formatted, also in a later run`() {
    val first = open()
    val before = first.isFormatted(A)
    first
      .lookup(A)
      .recordFormatted()
    first.save()

    assertThat(
      listOf(
        before,
        open()
          .isFormatted(A),
        open()
          .isFormatted(B)
      )
    )
    .isEqualTo(listOf(false, true, false))
  }

  @Test
  fun `options, scripts and formatters each have entries of their own`() {
    val cache = open()
    cache
      .lookup(A)
      .recordFormatted()
    cache.save()

    assertThat(
      mapOf(
        "same" to open()
          .isFormatted(A),
        "other options" to open().isFormatted(
          bytes = A,
          config = FormatConfig(maxLineLength = 100)
        ),
        "script" to open().isFormatted(
          bytes = A,
          isScript = true
        ),
        "other formatter" to open(formatter = "other")
          .isFormatted(A)
      )
    )
    .isEqualTo(
      mapOf(
        "same" to true,
        "other options" to false,
        "script" to false,
        "other formatter" to false
      )
    )
  }

  @Test
  fun `the order of disabled rules does not matter`() {
    val cache = open()
    cache
      .lookup(
        bytes = A,
        config = FormatConfig(
          disabledRules = linkedSetOf("sortImports", "expressionBody")
        ),
        isScript = false
      )
      .recordFormatted()
    cache.save()

    assertThat(
      open().isFormatted(
        bytes = A,
        config = FormatConfig(
          disabledRules = linkedSetOf("expressionBody", "sortImports")
        )
      )
    )
    .isTrue()
  }

  @Test
  fun `a damaged cache file acts as an empty one and is replaced`() {
    val cache = open()
    cache
      .lookup(A)
      .recordFormatted()
    cache.save()
    val file = directory
      .listFiles()
      .orEmpty()
      .single()
    val valid = file.readBytes()
    val damaged = mapOf(
      "empty" to ByteArray(0),
      "truncated" to valid.copyOf(valid.size - 1),
      "one entry short" to valid.copyOf(valid.size - 16),
      "longer" to valid + ByteArray(16),
      "foreign" to "not a cache".toByteArray()
    )

    val results = damaged.mapValues { (_, bytes) ->
      file.writeBytes(bytes)
      val reopened = open()
      val known = reopened.isFormatted(A)
      reopened
        .lookup(B)
        .recordFormatted()
      reopened.save()
      listOf(
        known,
        open()
          .isFormatted(A),
        open()
          .isFormatted(B)
      )
    }

    assertThat(results).isEqualTo(
      damaged.mapValues {
        listOf(false, false, true)
      }
    )
  }

  @Test
  fun `a run that adds nothing writes nothing`() {
    val cache = open()
    cache.lookup(A)
    cache.save()

    val files = directory
      .listFiles()
      .orEmpty()
      .toList()
    assertThat(files)
      .isEmpty()
  }

  @Test
  fun `saving leaves the other files in the directory alone`() {
    val others = (List(10) { "other-$it.cache" } + "notes.tmp").map {
      File(directory, it)
    }
    others.forEach {
      it.writeText("")
      it.setLastModified(0)
    }
    val cache = open()
    cache
      .lookup(A)
      .recordFormatted()
    cache.save()

    assertThat(others.filterNot(File::exists))
      .isEmpty()
  }

  @Test
  fun `a cache that cannot be written is ignored`() {
    val blocked = File(directory, "file")
    blocked.writeText("")
    val cache = open(directory = blocked)
    cache
      .lookup(A)
      .recordFormatted()
    cache.save()

    assertThat(
      open(directory = blocked)
        .isFormatted(A)
    )
    .isFalse()
  }

  @Test
  fun `runs that save at once keep each other's entries`() {
    val first = open()
    val second = open()
    first
      .lookup(A)
      .recordFormatted()
    second
      .lookup(B)
      .recordFormatted()
    first.save()
    second.save()

    assertThat(
      listOf(
        open()
          .isFormatted(A),
        open()
          .isFormatted(B)
      )
    )
    .isEqualTo(listOf(true, true))
  }

  @Test
  fun `only the most recently written formatters keep their files`() {
    val formatters = (1 .. 10).map { "formatter $it" }
    formatters.forEachIndexed { index, formatter ->
      val cache = open(formatter = formatter)
      cache
        .lookup(A)
        .recordFormatted()
      cache.save()
      directory
        .listFiles()
        .orEmpty()
        .forEach { it.setLastModified(it.lastModified() - (formatters.size - index) * 60_000L) }
    }

    assertThat(
      formatters.map {
        open(formatter = it)
          .isFormatted(A)
      }
    )
    .isEqualTo(List(2) { false } + List(8) { true })
  }

  private fun open(
    directory: File = this.directory,
    formatter: String = "test"
  ): ResultCache = checkNotNull(
    ResultCache.open(
      directory = directory,
      formatter = formatter
    )
  )

  private fun ResultCache.lookup(
    bytes: ByteArray
  ): ResultCache.Lookup = lookup(
    bytes = bytes,
    config = FormatConfig(),
    isScript = false
  )

  private fun ResultCache.isFormatted(
    bytes: ByteArray,
    config: FormatConfig = FormatConfig(),
    isScript: Boolean = false
  ): Boolean = lookup(
    bytes = bytes,
    config = config,
    isScript = isScript
  )
  .isFormatted

  private companion object {
    val A = "val a = 1\n".toByteArray()
    val B = "val b = 2\n".toByteArray()
  }
}
