package com.example.modifiers

import javax.inject.Inject

abstract class Shape(vararg private val sides: Int) {
  abstract protected fun area(): Double

  override public fun toString(): String = "Shape(${sides.size})"

  final override suspend inline operator public fun invoke(scale: Double): Double = area() * scale

  inner open class Cell(val index: Int)

  companion private object {
    const private val SCALE = 2.0
  }
}

data private class Point(val x: Int, val y: Int)

@JvmInline
value private class Id(val raw: Int)

annotation internal class Marker

sealed public interface Event

actual public fun interface Handler {
  fun handle(event: Event)
}

inline actual val platform: String
  get() = "jvm"

class Registry {
  lateinit private var cache: Cache
  lateinit @Inject private var service: Service

  var state: Int = 0
    inline private set
}

abstract class Ordered {
  public override suspend fun refresh() {}
  protected abstract fun parse()
}

private const val LIMIT = 10

internal data class Range(val from: Int, val to: Int)

class Commented {
  override /* legacy */ public fun render() {}
  inline /* fast */ internal fun draw() {}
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
