package com.example.imported

import com.example.model.Unit

fun reset(): Unit {
  state.clear()
}

class Cleaner {
  fun sweep(): Unit {
    dirt.clear()
  }
}
