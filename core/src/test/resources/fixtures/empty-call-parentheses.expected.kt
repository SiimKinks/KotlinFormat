package com.example.calls

val lazyName by lazy {
  compute()
}

fun rewritten(items: List<String>) {
  run {
    start()
  }
  config.load {
    reload()
  }
  config?.load {
    reload()
  }
  parse<Int> { token -> token.length }
  list.filter { it > 0 }
    .map { it * 2 }
    .forEach {
      println(it)
    }
  outer {
    child {
      work()
    }
  }
  println("names: ${items.map { it.trim() }}")
  `given a user` {
    check()
  }
  repeat(3) {
    run {
      tick()
    }
  }
}

fun kept(items: List<String>) {
  foo()() {
    work()
  }
  get() {
    fetch()
  }
  set() {
    store()
  }
  suspend() {
    work()
  }
  value() {
    read()
  }
  run() label@{
    work()
  }
  run() @Traced {
    work()
  }
  run(/* none */) {
    work()
  }
  run() /* then */ { work() }
  run()
  run(1) {
    work()
  }
  run(block = { work() })
}

open class Base(val id: Int)

class Child : Base() {
  fun work() {}
}

enum class Op {
  ADD() {
    override fun apply(a: Int, b: Int) = a + b
  },
  SUB() {
    override fun apply(a: Int, b: Int) = a - b
  };

  abstract fun apply(a: Int, b: Int): Int
}
