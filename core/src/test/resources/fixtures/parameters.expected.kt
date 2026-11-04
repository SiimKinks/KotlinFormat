fun single(value: String) {}

fun sum(a: Int, b: Int) = a + b

fun copy(source: Path, target: Path) {
  transfer(source, target)
}

override fun equals(left: Any?, right: Any?): Boolean = left == right

fun short(
  a: Int,
  b: String = "x"
) {}

fun annotated(
  @Named("x") value: String,
  vararg rest: Int
) {}

class Point(
  val x: Int,
  val y: Int
)

fun retry(
  times: Int,
  block: () -> Unit
) {}

fun optionalCallback(
  times: Int,
  callback: (() -> Unit)?
) {}

fun trailing(a: Int, b: Int) {}

fun singleTrailing(a: Int) {}
