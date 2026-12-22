class Commented(
  val first: Int, // First.
  val second: Int, // Last.
)

fun copied(
  first: // Why.
    Int, // Last.
) {}

val callback: (
  first: Int,
  second: Int, // Last.
) -> Unit = {}

val values = listOf(
  first,
  second, // Last.
)

fun inline(first: Int, second: Int) = first

enum class Bodies {
  FIRST {
    override fun next() = SECOND
  },
  SECOND {
    override fun next() = FIRST
  },
  ;

  abstract fun next(): Bodies
}
