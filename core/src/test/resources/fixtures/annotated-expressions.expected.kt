class Examples {
  override fun get(key: Key) =
      @Suppress("UNCHECKED_CAST")
      if (this.key == key) this as E else null

  override fun onOwnLine(key: Key) =
      @Suppress("UNCHECKED_CAST")
      if (this.key == key) this as E else null

  fun Window.dispatcher(): Dispatcher =
      @Suppress("UnsafeCastFromDynamic")
      asDynamic().coroutineDispatcher
        ?: WindowDispatcher(this).also {
          asDynamic().coroutineDispatcher = it
        }

  private fun dispatchers(block: (Dispatcher) -> Unit): Unit =
      @Suppress("DEPRECATION")
      listOf(First(), Second()).forEach {
        block(it)
      }

  val property =
      @Suppress("A")
      compute()

  val accessor get() =
      @Suppress("A")
      compute()

  val operand = selected ?: @Suppress("UNCHECKED_CAST") (parameter.read as (Statement, Int) -> T)

  val delegated by @Suppress("A") lazy {
    compute()
  }

  fun defaultValue(value: Int = @Suppress("A") compute()) = value

  fun statements() {
    @Suppress("UNCHECKED_CAST")
    block(elements[index] as E)
    @Suppress("UNCHECKED_CAST")
    return value as V
    @Suppress("SENSELESS_COMPARISON")
    if (metadata == null) return
    @Suppress("A") // End of line.
    if (x) return
    // A comment that is much too long to stay at the end of this line.
    @Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
    run()
    @Suppress("B", "C")
    @OptIn(D::class)
    // Own line.
    foo()
    @Suppress("E", "F")
    bar()
    @[Suppress("G") OptIn(H::class)]
    baz()
    @Suppress("I") a = b
    @Suppress("J") a + b
    @Suppress("K")
    a = b
  }

  fun positions() {
    forEach {
      @Suppress("UNCHECKED_CAST")
      block(it as K)
    }
    val mapped = items.map {
      @Suppress("UNCHECKED_CAST")
      (it as K)
    }
    if (a) @Suppress("A") foo() else bar()
    if (a) {
      @Suppress("B") // Only statement.
      foo()
    } else {
      // Comment first.
      @Suppress("C")
      bar()
    }
    if (a) {
      foo()
    } else {
      // A comment that moves above this annotation when it is too long.
      @Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
      bar()
    }
    when (a) {
      1 -> @Suppress("D") foo()
      else -> @Suppress("E") bar()
    }
    call(@Suppress("F") value)
    val sum = 1 + @Suppress("G") value
    a = @Suppress("H") value
    a += @Suppress("I") value
    a = @Suppress("J") value ?: other
  }
}
