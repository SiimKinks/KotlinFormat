// File header comment.
package com.example.comments

/* block */
fun first() { // after brace
  call() // trailing
  /* own line */
  other()
}

fun parameters(
  a: Int, // why a
  b: Int
) = a + b

class Holder { // after class brace
  /** Documented. */
  @Deprecated("x") // reason
  val value = 1
}

class LeadingParameterComments {
  private fun stealWithExclusiveMode(
    /* Only blocking OR only CPU */ onlyBlocking: Boolean
  ): Task? {
    log(onlyBlocking)
    return steal(onlyBlocking)
  }

  private fun tryExtractFromTheMiddle(
    index: Int,
    /* Only blocking OR only CPU */ onlyBlocking: Boolean
  ) {
    log(index)
    extract(onlyBlocking)
  }
}
