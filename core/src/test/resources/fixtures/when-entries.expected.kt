fun comments(x: Int) = when (x) { // Opening.
  // Own line, first.
  1 -> one() // End of line.
  2 -> two()

  // Own line, with a blank line above.
  3,
  4 -> many()
  /* Block. */
  5 -> five() // After a block.
  else -> other() // End of line, last.
  // Own line, last.
}

fun afterArrow(x: Int) {
  when (x) {
    1 -> // After the arrow.
      one()
    2,
    3 -> // After the arrow, with several conditions.
      many()
    4 ->
      // Own line after the arrow.
      // A second line.
      four()
    5 -> // After the arrow.
      // And on its own line.
      five()
    6 -> /* Block after the arrow. */
      six()
    7 -> // Before a block.
      seven()
    else -> // Before a nested when.
      when {
        x > 8 -> // Nested.
          eight()
        else -> nine()
      }
  }
}

fun guards(x: Any) = when (x) {
  1 if single -> one()
  2 if a && b -> two()
  3 if
      firstConditionIsLongEnough == expected &&
      secondConditionIsLongEnough -> three()
  4 if
      registeredDispatcher.isDispatchNeeded(coroutineContext) &&
      pendingContinuationsQueue.isNotEmptyAfterCleanup() -> four()
  is Failure if
      (x.error is RetryableError && attempts < maxAttempts) ||
      overrideRetries -> retry()
  !is Success if !x.isEmpty() -> four()
  in range if call(x) -> five()
  else -> other()
}

fun copied(x: Int) {
  when /* Comment in the header. */ (x) {
    1 -> one()
  }
  when (x) {
    1 /* Comment before a comma. */, 2 -> one()
  }
  when (x) {
    1 /* Comment before the arrow. */ -> one()
  }
  when (x) {
    1 if // Comment in a guard.
      a -> one()
  }
}
