package com.example.shadowed

class Unit

fun reset(): Unit {
  state.clear()
}

class Cleaner {
  fun sweep(): Unit {
    dirt.clear()
  }
}
