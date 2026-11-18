package com.siimkinks.kotlinformat.cli

import com.siimkinks.kotlinformat.FormatConfig
import com.siimkinks.kotlinformat.KotlinFormatter
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

internal class ResultCache private constructor(
  private val file: File,
  private val stored: List<Entry>
) {
  private val known = stored.toHashSet()
  private val used = ConcurrentHashMap.newKeySet<Entry>()

  @Volatile
  private var added = false

  private val prefixes = ConcurrentHashMap<Pair<FormatConfig, Boolean>, ByteArray>()

  fun lookup(
    bytes: ByteArray,
    config: FormatConfig,
    isScript: Boolean
  ): Lookup {
    val prefix = prefixes.getOrPut(config to isScript) {
      val options = config.copy(disabledRules = config.disabledRules.toSortedSet())
      "$options\u0000$isScript\u0000".toByteArray()
    }
    val digest = digests.get()
    digest.update(prefix)
    val hash = ByteBuffer.wrap(digest.digest(bytes))
    val entry = Entry(
      high = hash.getLong(),
      low = hash.getLong()
    )
    val formatted = entry in known
    if (formatted) used += entry
    return Lookup(
      entry = entry,
      isFormatted = formatted
    )
  }

  fun save() {
    if (!added) return
    try {
      val entries = LinkedHashSet<Entry>(used)
      entries += read(file)
      entries += stored
      val directory = file.parentFile
      directory.mkdirs()
      val temporary = File.createTempFile(file.name, ".tmp", directory)
      try {
        temporary.writeBytes(encode(entries.take(MAX_ENTRIES)))
        move(
          from = temporary,
          to = file
        )
      } finally {
        temporary.delete()
      }
      prune(directory)
    } catch (_: Exception) {}
  }

  private fun prune(directory: File) {
    val now = System.currentTimeMillis()
    val files = directory
      .listFiles()
      .orEmpty()
    files
      .filter {
        temporaryName.matches(it.name) &&
            now - it.lastModified() > STALE_TEMPORARY_MILLIS
      }
      .forEach(File::delete)
    files
      .filter { cacheName.matches(it.name) && it != file }
      .sortedByDescending(File::lastModified)
      .drop(MAX_FILES - 1)
      .forEach(File::delete)
  }

  inner class Lookup(
    private val entry: Entry,
    val isFormatted: Boolean
  ) {
    fun recordFormatted() {
      if (isFormatted) return
      used += entry
      added = true
    }
  }

  data class Entry(
    val high: Long,
    val low: Long
  )

  companion object {
    fun open(
      directory: File,
      formatter: String? = runningFormatter()
    ): ResultCache? {
      if (formatter == null) return null
      val name = MessageDigest
        .getInstance("SHA-256")
        .digest(formatter.toByteArray())
        .take(16)
        .joinToString("") {
          "%02x".format(it)
        }
      val file = File(directory, "$name$SUFFIX")
      return ResultCache(
        file = file,
        stored = read(file)
      )
    }

    fun defaultDirectory(): File? {
      val home = System
        .getProperty("user.home")
        ?.takeIf(String::isNotEmpty)
        ?.let(::File)
      val os = System
        .getProperty("os.name")
        .orEmpty()
        .lowercase()
      val base = when {
        os.startsWith("mac") -> home?.resolve("Library/Caches")
        os.startsWith("windows") -> System
          .getenv("LOCALAPPDATA")
          ?.takeIf(String::isNotEmpty)
          ?.let(::File)
        else -> System
          .getenv("XDG_CACHE_HOME")
          ?.takeIf { it.startsWith("/") }
          ?.let(::File)
          ?: home?.resolve(".cache")
      }
      return base?.resolve("kotlinformat")
    }

    fun runningFormatter(): String? = try {
      val classPath = System
        .getProperty("java.class.path")
        ?.takeIf(String::isNotEmpty)
        ?.split(File.pathSeparatorChar)
      val roots = classPath
        ?: listOfNotNull(
          ProcessHandle
            .current()
            .info()
            .command()
            .orElse(null)
        )
      when {
        roots.isEmpty() -> null
        else -> buildString {
          appendLine(KotlinFormatter.VERSION)
          appendLine(System.getProperty("java.version"))
          roots
            .map(::File)
            .forEach { root ->
              root.walkTopDown()
                .filter(File::isFile)
                .forEach {
                  appendLine("${it.path} ${it.length()} ${it.lastModified()}")
                }
            }
        }
      }
    } catch (_: Exception) {
      null
    }

    private const val MAGIC = 0x4b464d54_43414331L
    private const val HEADER_BYTES = 12
    private const val ENTRY_BYTES = 16
    private const val MAX_ENTRIES = 200_000
    private const val MAX_FILES = 8
    private const val STALE_TEMPORARY_MILLIS = 60 * 60 * 1000L
    private const val SUFFIX = ".cache"

    private val cacheName = Regex("[0-9a-f]{32}\\.cache")
    private val temporaryName = Regex("[0-9a-f]{32}\\.cache.*\\.tmp")

    private val digests = ThreadLocal.withInitial {
      MessageDigest.getInstance("SHA-256")
    }

    private fun read(file: File): List<Entry> = try {
      val buffer = ByteBuffer.wrap(file.readBytes())
      when {
        buffer.remaining() < HEADER_BYTES || buffer.getLong() != MAGIC -> emptyList()
        else -> {
          val count = buffer.getInt()
          when {
            count < 0 ||
                buffer
                  .remaining()
                  .toLong() != count.toLong() * ENTRY_BYTES -> emptyList()
            else -> List(count) {
              Entry(
                high = buffer.getLong(),
                low = buffer.getLong()
              )
            }
          }
        }
      }
    } catch (_: Exception) {
      emptyList()
    }

    private fun encode(entries: List<Entry>): ByteArray {
      val buffer = ByteBuffer.allocate(HEADER_BYTES + entries.size * ENTRY_BYTES)
      buffer.putLong(MAGIC)
      buffer.putInt(entries.size)
      entries.forEach { entry ->
        buffer.putLong(entry.high)
        buffer.putLong(entry.low)
      }
      return buffer.array()
    }

    private fun move(from: File, to: File) {
      try {
        Files.move(
          from.toPath(),
          to.toPath(),
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING
        )
      } catch (_: AtomicMoveNotSupportedException) {
        Files.move(
          from.toPath(),
          to.toPath(),
          StandardCopyOption.REPLACE_EXISTING
        )
      }
    }
  }
}
