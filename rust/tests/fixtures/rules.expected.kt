package com.example.rules

import com.example.A

val a = 1
val b = 2 // b
val c = 3 // c

fun statements() {
  first()
  second()
  third()
  run {
    fourth()
  }
  val lambda = make();
  {
    kept()
  }
}

fun loneSemicolons() {
  first()
  // A comment after a semicolon line.
  second()
  third()
  // A comment before a semicolon line.
  fourth()
  fifth()

  sixth()

  seventh()

  eighth()
  // A comment after the semicolon.
  ninth()
}

fun branches(ready: Boolean) {
  if (ready) start() else stop()
  if (first) one() else if (second) two() else three()
  if (done) {
    finish()
  } else {
    retry()
  }
  if (outer) {
    if (inner) {
      x()
    } else {
      if (other) y()
    }
  } else {
    z()
  }
  val chosen = if (ready) 1 else 2
  when {
    open -> if (fresh) load()
    else -> close()
  }
}

fun whenEntries(y: Int) {
  val x = when (y) {
    1 -> a
    else -> b
  }
  when (y) {
    1 -> a // after
    else -> {
      b()
      c()
    }
  }
  when (y) {
    1 -> a
    2 -> b
    /* note */
    else -> c
  }
  when {
    a -> x();
    { f } -> t
  }
  a()
  /* c */
  b()
}

enum class Color {
  RED,
  GREEN;

  fun next() = GREEN
}

fun typed(): Int = 1

fun untyped() {
  return work()
}

fun commented(): Int {
  // why
  return 2
}

fun delegated(): Int = compute()

class Empty

interface Marker

object Singleton

class WithCompanion {
  companion object
}

val anonymous = object : Marker {}

class Service {
  private val retries = 3
  private val timeout: Long = 30
  private val big = 3000000000L
  private val ratio = -0.5
  private val name = "service-$retries"
  private val nickname: String? = "svc"
  internal var enabled = true
  val publicLimit: Int = 10
  private val parser = KotlinParser()

  private val items: List<String>
    field = mutableListOf()

  private fun one() = 1

  private fun label() = "x"

  fun publicOne(): Int = 1

  fun local() {
    val count = 0

    fun helper() = 'c'
  }
}

class Literals {
  private val hex = 0x7FFF_FFFF
  private val binary = 0b1010
  private val hexLong = 0xFFL
  private val wideHex: Long = 0x8000_0000
  private val unsigned: UInt = 255u
  private val unsignedHex: UInt = 0xFFu
  private val unsignedBinary: UInt = 0b1u
  private val unsignedLong: ULong = 0xFFFF_FFFF_FFFF_FFFFuL
  private val maxLong: Long = 0x7FFF_FFFF_FFFF_FFFF
  private val maxLongSuffixed = 0x7FFF_FFFF_FFFF_FFFFL
  private val outOfRange: Long = 0x8000_0000_0000_0000
}

class Counter {
  private var count = 0
    set(value) {
      field = value.coerceAtLeast(0)
    }

  private val max get() = 10
  private val computed get() = 10

  private var flag: Boolean
    get() = true
    set(value) {}

  private val lazyName: String by lazy { "x" }
  private var value: Number = 1
  private var label: CharSequence = "x"
}

class Accessors {
  var sameLine = 0
    get() = field + 1
    set(value) {
      field = value - 1
    }

  var ownLines = 0
    get() = field + 1
    set(value) {
      field = value - 1
    }

  var commented = 0
    get() = field + 1 // why
    set(value) {
      field = value - 1
    }

  var setterFirst = 0
    set(value) = println(value)
    get() = 1

  var last = 0
    get() = field + 1;

  val next = 1
}

class WhenEntries {
  fun redundant(event: Event) {
    when (event) {
      is Start -> pongRef.tell(Ball(0), self)
      is Ball -> pongRef.tell(Ball(count = event.count + 1), self)
      is Check -> if (event.count >= N_MESSAGES) {
        stop()
        reset()
      } else {
        next()
      }
      is Assign -> count = 1
      is Nested -> when (event.kind) {
        Kind.A -> first()
        else -> second()
      }
      else -> {}
    }
    log(event)
  }

  fun kept(event: Event): Any {
    val lambda = when (event) {
      is Start -> {
        {
          work()
        }
      }
      else -> noop
    }
    val assigned = when (event) {
      is Start -> {
        count = 1
      }
      else -> {
        count = 2
      }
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
      else -> {
        label@{
          work()
        }
      }
    }
  }
}
