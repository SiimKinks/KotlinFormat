package com.example.rules;

import com.example.A;

val a = 1; val b = 2 // b
val c = 3; // c

fun statements() {
  first(); second()
  third();
  run { fourth(); };
  val lambda = make();
  { kept() }
}

enum class Color { RED, GREEN; fun next() = GREEN }

fun typed(): Int { return 1 }

fun untyped() { return work() }

fun commented(): Int {
  // why
  return 2
}

fun delegated(): Int { return compute() }

class Empty {   }

interface Marker {}

object Singleton {
}

class WithCompanion {
  companion object {}
}

val anonymous = object : Marker {}

class Service {
  private val retries: Int = 3
  private val timeout: Long = 30
  private val big: Long = 3000000000L
  private val ratio: Double = -0.5
  private val name: String = "service-$retries"
  private val nickname: String? = "svc"
  internal var enabled: Boolean = true
  val publicLimit: Int = 10
  private val parser: KotlinParser = KotlinParser()
  private val items: List<String> field = mutableListOf()

  private fun one(): Int { return 1 }
  private fun label(): String = "x"
  fun publicOne(): Int = 1

  fun local() {
    val count: Int = 0
    fun helper(): Char = 'c'
  }
}

class Counter {
  private var count: Int = 0
    set(value) { field = value.coerceAtLeast(0) }
  private val max: Int get() = 10
  private val computed: Int get() { return 10 }
  private var flag: Boolean
    get() = true
    set(value) {}
  private val lazyName: String by lazy { "x" }
  private var value: Number = 1
  private var label: CharSequence = "x"
}

class WhenEntries {
  fun redundant(event: Event) {
    when (event) {
      is Start -> { pongRef.tell(Ball(0), self) }
      is Ball -> {
        pongRef.tell(Ball(count = event.count + 1), self)
      }
      is Check -> {
        if (event.count >= N_MESSAGES) {
          stop()
          reset()
        } else {
          next()
        }
      }
      is Assign -> { count = 1 }
      is Nested -> { when (event.kind) { Kind.A -> { first() } else -> { second() } } }
      else -> { }
    }
    log(event)
  }

  fun kept(event: Event): Any {
    val lambda = when (event) {
      is Start -> { { work() } }
      else -> { noop }
    }
    val assigned = when (event) {
      is Start -> { count = 1 }
      else -> { count = 2 }
    }
    return when (event) {
      is Start -> {
        val started = start()
      }
      is Ball -> {
        first()
        second()
      }
      is Stop -> {
        // Stops the actor.
        stop()
      }
      else -> { label@{ work() } }
    }
  }
}
