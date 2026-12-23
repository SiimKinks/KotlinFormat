package a

val function = consume(fun() = first or second)
val sum = fun() = first + second
val index = values[fun(): Int = first - second]
val branch = consume(if (ready) first or second else third or fourth)

val delegate = consume(
  object : Source by first or second {
    val value = first

    fun negative() = -value
  }
)

val result = consume(fun() = return first)

val block = consume(
  fun() {
    first
    -second
  }
)

val commented = consume(
  if (ready) first // why
    or second else third
)

val commentedCall = consume(
  if (ready) first
    /* why */
    (second) else third
)

val commentedReference = consume(
  if (ready) first // why
    ::second else third
)

val movableLambda = consume(
  if (ready) {
    first(1) // why
      { second }
  } else {
    third
  }
)

val movable = consume(
  if (ready) {
    first && // why
        second
  } else {
    third
  }
)

class Holder(val create: () -> Int = fun() = first or second)

fun statements(value: Int) {
  when (val sum = first + second) {
    1 -> first
    -1 -> second
    else -> sum
  }
  if (value > 0) first
  -second
  while (value > first) {
    next()
    +value
  }
}
