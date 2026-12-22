fun create(): Foo = object : Foo {
  override fun size(): Int = 1

  override val name: String get() = "foo"
}

fun total(): Int = run {
  fun one() = 1
  one() + one()
}

val supplier: () -> () -> Int get() = fun(): () -> Int = fun() = 1
