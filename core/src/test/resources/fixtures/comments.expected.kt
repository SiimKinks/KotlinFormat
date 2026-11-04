// File header comment.
package com.example.comments

/* block */
fun first() {
  // after brace
  call() // trailing
  /* own line */
  other()
}

fun parameters(
  a: Int, // why a
  b: Int
) = a + b

class Holder {
  // after class brace
  /** Documented. */
  @Deprecated("x") // reason
  val value = 1
}
