class Forms {
  val spaced: List<String>
    field = mutableListOf()

  val typed: List<String>
    field: MutableList<String> = mutableListOf()

  val long: Map<String, Int>
    field = linkedMapOf(
      "a" to 1,
      "b" to 2,
      "c" to 3,
      "d" to 4,
      "e" to 5,
      "f" to 6,
      "g" to 7,
      "h" to 8,
      "i" to 9,
      "j" to 10
    )

  val typedLong: Long
    field: Atomic<Long> = atomic(
      0L,
      somethingVeryLongThatForcesThisToBreak,
      anotherVeryLongArgumentThatKeepsGoingOnAndOn
    )

  val chain: List<Int>
    field = items
      .filter { it.active }
      .map { it.id }

  val operation: Int
    field = firstOperandThatIsQuiteLongAndGoesOn +
      secondOperandThatIsQuiteLongAndGoesOn +
      thirdOperandThatIsQuiteLongAndGoesOn

  val elvis: Int
    field = firstOperandThatIsQuiteLongAndGoesOn
      ?: secondOperandThatIsQuiteLongAndGoesOn
      ?: thirdOperandThatIsQuiteLongAndGoesOn

  val conditional: Int
    field = if (a) {
      1
    } else {
      2
    }

  val lambda: Lazy<Int>
    field = lazy {
      compute()
    }

  val anonymous: Foo
    field = object : Foo {
      override fun bar() = 1
    }

  val longHead: Int
    field =
        someVeryLongFactoryFunctionNameThatGoesOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOnAndOn(
          first
        )

  val longString: String
    field =
        "a string that is much too long to fit on this line because it just keeps going and going and going on and on"

  val annotated: Int
    field =
        @Suppress("A")
        compute()
}

class Surroundings {
  val first: List<String>
    field = mutableListOf() // Trailing.

  val single = 1

  val second: List<String>
    // Own line.
    field = mutableListOf()

  val withGetter: List<String>
    get() = field
    field = mutableListOf()

  val documented: List<String>
    /** Doc. */
    field = mutableListOf()

  val modified: List<String>
    private field = mutableListOf()

  val commented: List<String>
    field = // After the equals sign, so the field is copied.
      mutableListOf()
}
