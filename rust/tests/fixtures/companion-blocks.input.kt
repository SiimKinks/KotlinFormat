class First {
  companion {}
  val x = 1
}

class Second {
  companion {}

  // Creates nothing
  private fun create() {}
}

class Last { companion {} }

class Named {
  companion object {}
  fun create() {}
}
