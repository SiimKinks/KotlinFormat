package com.example.units

import kotlin.Unit

interface Task {
  fun cancel(): Unit
  fun describe(): String
}

expect fun initialize(): Unit

abstract class Job {
  abstract fun halt(): Unit
}

fun plain(): Unit {
  log("plain")
}

class Worker : Runnable {
  override fun run(): Unit {
    work()
  }

  public fun start(): Unit { work() }

  private fun stop() : Unit
  {
    halt()
  }
}

actual fun configure(): Unit {
  apply()
}

fun register(
  name: String,
  handler: () -> Unit,
  priority: Int = 0,
): Unit {
  handlers[name] = handler
}

fun <T> notify(listener: T): Unit where T : Listener, T : Closeable {
  listener.onEvent()
}

fun check(value: Int?): Unit {
  if (value == null) return
  consume(value)
}

fun dump(items: List<String>): Unit {
  items.forEach {
    if (it.isEmpty()) return@forEach
    println(it)
  }
}

fun measure(items: List<String>): Unit {
  val sizes = items.map {
    if (it.isEmpty()) return@map 0
    it.length
  }
  report(sizes)
}

val action = fun(): Unit { work() }

fun commented(): Unit /* done */ { work() }

fun reset(): Unit = state.clear()

fun refresh(): Unit = run()

fun forward(enabled: Boolean): Unit {
  if (enabled) return compute()
  log("disabled")
}

fun poll(): Unit {
  log("polling")
  return@poll compute()
}

fun flush() /* sync */ : Unit {
  sync()
}

fun qualified(): kotlin.Unit {
  work()
}

fun unsupported(): Unit? {
  throw UnsupportedOperationException()
}

fun annotated(): @Suppress("unused") Unit {
  work()
}
