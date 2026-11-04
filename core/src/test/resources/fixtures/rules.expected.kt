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

enum class Color { RED, GREEN; fun next() = GREEN }

fun typed(): Int = 1

fun untyped() {
  return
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
