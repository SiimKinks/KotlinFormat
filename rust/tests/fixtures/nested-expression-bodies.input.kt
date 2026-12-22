fun create(): Foo {
  return object : Foo {
    override fun size(): Int {
      return 1
    }

    override val name: String
      get() {
        return "foo"
      }
  }
}

fun total(): Int {
  return run {
    fun one(): Int {
      return 1
    }
    one() + one()
  }
}

val supplier: () -> () -> Int
  get() {
    return fun(): () -> Int { return fun(): Int { return 1; } }
  }
