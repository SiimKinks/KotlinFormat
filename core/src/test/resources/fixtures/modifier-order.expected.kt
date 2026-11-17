package com.example.modifiers

import javax.inject.Inject

abstract class Shape(private vararg val sides: Int) {
  protected abstract fun area(): Double

  public override fun toString(): String = "Shape(${sides.size})"

  public final override suspend inline operator fun invoke(
    scale: Double
  ): Double = area() * scale

  open inner class Cell(val index: Int)

  private companion object {
    private const val SCALE = 2.0
  }
}

private data class Point(
  val x: Int,
  val y: Int
)

@JvmInline
private value class Id(val raw: Int)

internal annotation class Marker

public sealed interface Event

public actual fun interface Handler {
  fun handle(event: Event)
}

actual inline val platform: String get() = "jvm"

class Registry {
  private lateinit var cache: Cache

  private @Inject
  lateinit var service: Service

  var state: Int = 0
    private inline set
}

abstract class Ordered {
  public override suspend fun refresh() {}

  protected abstract fun parse()
}

private const val LIMIT = 10

internal data class Range(
  val from: Int,
  val to: Int
)

class Commented {
  override /* legacy */
  public fun render() {}

  inline /* fast */
  internal fun draw() {}
}

inline fun <reified T> Any.cast(): T = this as T

inline fun launch(vararg crossinline actions: () -> Unit) {}

fun collect(vararg noinline sinks: (String) -> Unit) {}

interface Source<out T> {
  fun next(): T
}

interface Sink<in T> {
  fun put(value: T)
}
