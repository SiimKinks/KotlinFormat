@file:Suppress

package com.example

@Target
annotation class Marker

@Deprecated("Old")
@Marker
class Declaration @Inject constructor(@Named val name: String) {
  @get:Rule
  val rule = TestRule()

  @field:Inject
  lateinit var injected: Service

  @Test
  fun test() {}

  @[Marker Other]
  fun list() {}

  @Marker
  fun tight() {}

  @Marker
  @Other
  fun adjacent() {}

  @Marker
  /* why */
  fun commentAfter() {}

  fun parameter(
    @Marker value: Int,
    block: @Composable (Int) -> Unit,
    typed: @Marker Int
  ) {}
}

class Expressions {
  fun values() {
    val lambda =
        @Marker
        { x }
    val reference =
        @Marker
        ::function
    val negative =
        @Marker
        -x
    @Marker
    call()
  }
}

class Skips @Marker() (val x: Int) {
  fun statement() {
    @Marker()
    (x + y)
  }

  fun nullableParenthesized(value: @Marker() (Int)?) {}

  fun receiverFunctionType(block: @Marker() (Int).() -> Unit) {}

  @Marker(/* why */)
  fun commentInside() {}

  fun negation() {
    val not =
        @Marker()
        !flag
  }

  @Marker(1)
  @Other(name = "x")
  fun withArguments() {}
}
