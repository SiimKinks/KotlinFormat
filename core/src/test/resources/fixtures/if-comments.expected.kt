class Examples {
  fun afterCondition() {
    if (mutex.tryLock()) { // if we can acquire the lock
      doLockedSignalCompleted(cause, handled)
    }
    if (ready) {
      // Own line.
      start()
    }
    if (a) {
      /* inline */
      b()
    } else {
      c()
    }
  }

  fun endOfBranch() {
    if (isSelected) {
      complete() // Fast path
    } else {
      doSelectSuspend() // Slow path
    }
    if (a) {
      b() /* trailing */
    } else {
      c()
    }
  }

  fun beforeElse() {
    val value = if (isClosedForReceive) {
      null
    } else if (lastConflatedElement === NO_ELEMENT) {
      // Is there sent element?
      null
    } else {
      // Return the last sent element.
      lastConflatedElement as E
    }
  }

  fun afterElse() {
    if (m == Empty) {
      transfer()
    } else /* m == Deleted */ {
      swap()
    }
    if (a) {
      b()
    } else { // After else.
      c()
    }
    if (a) {
      b()
    } else /* inline */ {
      c()
    }
  }

  fun doSelect(): R = if (isSelected) {
    complete() // Fast path
  } else {
    doSelectSuspend() // Slow path
  }

  fun whenEntry() = when (capacity) {
    RENDEZVOUS -> {
      if (suspend) {
        BufferedChannel() // Rendezvous.
      } else {
        ConflatedBufferedChannel()
      } // Buffer overflow.
    }
    else -> other()
  }

  fun noOtherComments() {
    if (a) b() else c() // Stays at the end of the line.
  }

  fun copied() {
    if (a) {
      b()
    } // After a block.
    else {
      c()
    }
    if (/* In the condition. */ a) b()
  }
}
