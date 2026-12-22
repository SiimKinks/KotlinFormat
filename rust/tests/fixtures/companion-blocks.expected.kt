class First {
  companion {}

  val x = 1
}

class Second {
  companion {}

  // Creates nothing
  private fun create() {}
}

class Last {
  companion {}
}

class Named {
  companion object

  fun create() {}
}

class Members {
  val a = 1

  companion {
    val limit: Int = 1

    public fun one(): Int = 1

    private val size = 2

    class Nested
  }

  val b = 1

  /** Documents the block. */
  companion { // opening
    // only a comment
  }

  // above
  companion /* between */ {
    val x = 1
  } // after

  companion {
    val y = 1
  }
}

expect class Platform {
  companion {
    class Nested()

    val name: String
  }
}

enum class Direction {
  UP;

  companion {
    val first = UP
  }

  fun turn() {}
}

class HeadersBefore {
  class One()

  companion {
    val a = 1
  }

  class Two<T> where T : Any?

  companion {
    val b = 1
  }

  class Three {}

  companion {
    val c = 1
  }

  companion object {}

  companion {
    val d = 1
  }

  class Four;

  companion {
    val e = 1
  }

  class Five {
    val x = 1
  }

  companion {
    val f = 1
  }
}
