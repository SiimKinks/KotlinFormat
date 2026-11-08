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

class AnnotationComments {
  @Test // overrides previous buffer
  fun trailing() = checkConflate(1, BufferOverflow.DROP_LATEST) {
    buffer(42)
  }

  @Test
  // capacity == -1 means "no buffer"
  fun ownLine() {}

  @Test
  @Ignore // TODO: propagate cancellation before running listeners.
  public fun second() {}

  @PublishedApi // Binary compatibility
  internal val property = 1

  @Serializable // keeps the name
  class Nested

  @A
  /* inline */
  @B
  fun inlineBetween() {}

  @A /* end */
  fun blockAtEnd() {}

  public // why public
  fun afterKeyword() {}

  @Deprecated(
    level = DeprecationLevel.HIDDEN,
    message = "Since 1.2.0, binary compatibility with versions <= 1.1.x"
  ) // Since 1.4
  fun brokenAnnotation() {}

  // do not remove the MULTIPLE_DEFAULTS suppression: required in K2
  @Suppress("MULTIPLE_DEFAULTS_INHERITED_FROM_SUPERTYPES_DEPRECATION_WARNING")
  final override fun overflowingFirst() {}

  /** Documented. */
  @PublishedApi
  // do not remove the MULTIPLE_DEFAULTS suppression: required in K2
  @Suppress("MULTIPLE_DEFAULTS_INHERITED_FROM_SUPERTYPES_DEPRECATION_WARNING")
  internal fun overflowingSecond() {}

  override val isClosedForSend: Boolean
    // Protect by lock.
    get() = lock.withLock { super.isClosedForSend }
}
