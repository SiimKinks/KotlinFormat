package demo

external class Handle : JsAny {    /**
     * @suppress
     */
    val id: Int
}

class Members { fun first() {} /** Returns the second
   * value.
   */ fun second() {}
}

fun first() {} /** Returns the second
 * value.
 */ fun second() {}

val local = run { /** The first
 * value.
 */ val first = 1
  first }

fun parameters(/** The first
 * value.
 */ first: Int, second: Int) {}

class Properties( /** The first
 * value.
 */ val first: Int)

enum class Entries { /** The first
 * entry.
 */ FIRST, /** The second
 * entry.
 */ SECOND }

fun entries(value: Int) = when (value) { /** The first
 * entry.
 */ 1 -> 2
  else -> 3 }

@Marker /** A marked
 * class.
 */ class Marked

object Empty { /** Nothing
 * here.
 */ }

val argument = listOf( /** The first
 * value.
 */ 1, 2)

fun statements() { first() /** After the first
   * call.
   */
  second() }
